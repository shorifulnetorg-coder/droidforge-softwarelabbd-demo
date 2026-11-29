const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const ADMIN_UID = "admin_uid_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

const past = () => new Date(Date.now() - 1000);

test("Unauthenticated user cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("operators").where("active", "==", true).get());
  await assertFails(db.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("deposits").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("settings").doc("app").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Unauth",
      phone: "01700000000",
      email: "a@b.com",
      balance: 0,
      bonus: 0,
      refCode: "ABC123",
      refBy: "",
      blocked: false,
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("User registration, refCode creation, and profile update succeed with valid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice Rahman",
      phone: "01711111111",
      email: "alice@example.com",
      balance: 0,
      bonus: 0,
      refCode: "ALICE1",
      refBy: "",
      blocked: false,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  await assertSucceeds(
    aliceDb.collection("refCodes").doc("ALICE1").set({
      refCode: "ALICE1",
      ownerUid: ALICE_UID,
      createdAt: past(),
    })
  );

  // Valid profile update (name + phone only)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Alice K.",
      phone: "01722222222",
      updatedAt: past(),
    })
  );

  // Reject self-balance tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balance: 5000,
      updatedAt: past(),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      name: "Hacker",
      isAdmin: true,
      updatedAt: past(),
    })
  );
});

test("User cannot self-grant balance on signup or read/write another user's profile", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      name: "Bob",
      phone: "01800000000",
      email: "bob@example.com",
      balance: 1000,
      bonus: 0,
      refCode: "BOB123",
      refBy: "",
      blocked: false,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      phone: "01711111111",
      email: "alice@example.com",
      balance: 100,
      bonus: 0,
      refCode: "ALICE1",
      refBy: "",
      blocked: false,
      createdAt: past(),
      updatedAt: past(),
    });
  });

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
});

test("Atomic order batch deducts exact total and blocks unbacked orders", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "Alice",
      phone: "01711111111",
      email: "alice@example.com",
      balance: 200,
      bonus: 50,
      refCode: "ALICE1",
      refBy: "",
      blocked: false,
      createdAt: past(),
      updatedAt: past(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const orderRef = aliceDb.collection("orders").doc("order_001");
  const userRef = aliceDb.collection("users").doc(ALICE_UID);

  // Valid atomic batch: total = 100 (50 bonus + 50 main)
  const batch = aliceDb.batch();
  batch.set(orderRef, {
    userId: ALICE_UID,
    type: "recharge",
    sub: "Prepaid",
    title: "Grameenphone Recharge",
    operatorName: "Grameenphone",
    number: "01711111111",
    amount: 100,
    fee: 0,
    total: 100,
    paidBonus: 50,
    paidMain: 50,
    status: "pending",
    createdAt: past(),
    updatedAt: past(),
  });
  batch.update(userRef, {
    balance: 150,
    bonus: 0,
    lastTx: "order_001",
    updatedAt: past(),
  });
  await assertSucceeds(batch.commit());

  // Standalone order without user deduction must fail
  await assertFails(
    aliceDb.collection("orders").doc("order_002").set({
      userId: ALICE_UID,
      type: "recharge",
      title: "Free Recharge",
      number: "01711111111",
      amount: 50,
      fee: 0,
      total: 50,
      paidBonus: 0,
      paidMain: 50,
      status: "pending",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Filtered query succeeds, unfiltered fails
  await assertSucceeds(aliceDb.collection("orders").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("orders").get());
});

test("Deposits: user can submit pending deposit, cannot self-approve, cannot read Bob's deposits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("deposits").doc("dep_001").set({
      userId: ALICE_UID,
      amount: 500,
      method: "bkash",
      fromNumber: "01711111111",
      trxId: "TRX123456",
      status: "pending",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Cannot create already done deposit
  await assertFails(
    aliceDb.collection("deposits").doc("dep_002").set({
      userId: ALICE_UID,
      amount: 500,
      method: "bkash",
      fromNumber: "01711111111",
      trxId: "TRX999999",
      status: "done",
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Cannot self-approve
  await assertFails(
    aliceDb.collection("deposits").doc("dep_001").update({
      status: "done",
      updatedAt: past(),
    })
  );

  await assertSucceeds(aliceDb.collection("deposits").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("deposits").doc("dep_001").get());
});

test("Admin security: verified admin email succeeds, spoofed unverified email fails", async () => {
  const spoofDb = testEnv.authenticatedContext(BOB_UID, {
    email: "shoriful.net.org@gmail.com",
    email_verified: false,
  }).firestore();

  await assertFails(
    spoofDb.collection("settings").doc("app").set({
      siteName: "Hacked",
      minDeposit: 50,
      minRecharge: 10,
      minSend: 50,
      minCash: 100,
      updatedAt: past(),
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "shoriful.net.org@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(
    adminDb.collection("settings").doc("app").set({
      siteName: "MyTelecom",
      tagline: "রিচার্জ • অফার • আর্ন",
      minDeposit: 50,
      minRecharge: 10,
      minSend: 50,
      minCash: 100,
      signupBonus: 0,
      updatedAt: past(),
    })
  );

  await assertSucceeds(
    adminDb.collection("operators").doc("op_gp").set({
      name: "Grameenphone",
      shortName: "GP",
      colorHex: "#0EA5E9",
      active: true,
      order: 1,
      createdAt: past(),
      updatedAt: past(),
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("operators").where("active", "==", true).get());
  await assertFails(aliceDb.collection("operators").get());
});
