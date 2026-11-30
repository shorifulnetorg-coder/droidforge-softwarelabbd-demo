const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const SUPER_ADMIN_UID = "super_admin_1";
const ADMIN_UID = "admin_2";
const MOD_UID = "mod_3";
const SUPPORT_UID = "support_4";
const REVIEWER_UID = "reviewer_5";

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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function nowPast() {
  return new Date(Date.now() - 1000);
}

test("Unauthenticated requests fail across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("memberUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("media_metadata").get());
  await assertFails(unauthDb.collection("call_recordings").get());
  await assertFails(unauthDb.collection("audit_logs").get());
  await assertFails(unauthDb.collection("deletion_logs").get());
  await assertFails(unauthDb.collection("app_settings").doc("global").get());
});

test("User profile, PII private subcollection isolation, and suspension protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Nexora",
      username: "alice_n",
      bio: "Hey there! Using Nexora Connect.",
      online: true,
      discoverable: true,
      showOnlineStatus: true,
      showLastSeen: true,
      readReceiptsEnabled: true,
      suspended: false,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Regular user CANNOT self-unsuspend or modify suspended flag if suspended
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({ suspended: true });
  });
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ suspended: false, updatedAt: nowPast() }));

  // Bob CANNOT read Alice private config
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private").doc("config").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: nowPast() }));
});

test("Chats & Messages: non-existent DM get(), member scoping, media_metadata, and auto-delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = nowPast();

  // Getting a non-existent deterministic DM chat doc must succeed (no PERMISSION_DENIED)
  await assertSucceeds(aliceDb.collection("chats").doc("dm_alice_123_bob_456").get());

  // Create direct chat
  await assertSucceeds(
    aliceDb.collection("chats").doc("dm_alice_123_bob_456").set({
      chatType: "DIRECT",
      title: "",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      typingUids: [],
      autoDeleteSeconds: 60,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Send message + media_metadata
  await assertSucceeds(
    aliceDb.collection("chats").doc("dm_alice_123_bob_456").collection("messages").doc("msg_1").set({
      chatId: "dm_alice_123_bob_456",
      senderId: ALICE_UID,
      senderName: "Alice Nexora",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "IMAGE",
      text: "Photo",
      mediaUrl: "https://example.com/photo.jpg",
      mediaName: "photo.jpg",
      mediaMimeType: "image/jpeg",
      mediaSizeBytes: 12345,
      storagePath: "chat_media/dm_alice_123_bob_456/alice_123/photo.jpg",
      reactions: {},
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      deletedForEveryone: false,
      autoDeleteSeconds: 60,
      expiresAt: new Date(Date.now() + 60000),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("media_metadata").doc("media_1").set({
      chatId: "dm_alice_123_bob_456",
      messageId: "msg_1",
      senderId: ALICE_UID,
      senderName: "Alice Nexora",
      memberUids: [ALICE_UID, BOB_UID],
      mediaType: "IMAGE",
      fileName: "photo.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 12345,
      storagePath: "chat_media/dm_alice_123_bob_456/alice_123/photo.jpg",
      downloadUrl: "https://example.com/photo.jpg",
      expiresAt: new Date(Date.now() + 60000),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can query messages and media_metadata scoped to memberUids
  await assertSucceeds(
    bobDb.collection("chats").doc("dm_alice_123_bob_456").collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(bobDb.collection("media_metadata").where("memberUids", "array-contains", BOB_UID).get());

  // Charlie cannot read chat, messages, or media_metadata
  await assertFails(charlieDb.collection("chats").doc("dm_alice_123_bob_456").get());
  await assertFails(charlieDb.collection("media_metadata").doc("media_1").get());
});

test("Admin RBAC 5 roles: Super Admin, Admin, Moderator, Support, Content Reviewer + Audit Logs", async () => {
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: "shoriful.k.c@gmail.com",
    email_verified: true,
    adminRole: "SUPER_ADMIN",
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { adminRole: "ADMIN" }).firestore();
  const modDb = testEnv.authenticatedContext(MOD_UID, { adminRole: "MODERATOR" }).firestore();
  const supportDb = testEnv.authenticatedContext(SUPPORT_UID, { adminRole: "SUPPORT" }).firestore();
  const reviewerDb = testEnv.authenticatedContext(REVIEWER_UID, { adminRole: "CONTENT_REVIEWER" }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast();

  // Seed chat, message, media_metadata, and call_recording
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("chats").doc("chat_ab").set({
      chatType: "DIRECT",
      title: "",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      typingUids: [],
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("chats").doc("chat_ab").collection("messages").doc("m1").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Secret text",
      reactions: {},
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      deletedForEveryone: false,
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("call_recordings").doc("rec_1").set({
      callId: "call_1",
      callType: "VIDEO",
      roomName: "nexora_call_1",
      participantUids: [ALICE_UID, BOB_UID],
      consentedUids: [ALICE_UID, BOB_UID],
      storagePath: "recordings/call_1/rec.mp4",
      durationSeconds: 30,
      retentionDays: 30,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // 1. SUPER_ADMIN can assign MODERATOR, ADMIN, etc., and update app_settings
  await assertSucceeds(
    superAdminDb.collection("admins").doc(MOD_UID).set({
      uid: MOD_UID,
      email: "mod@nexora.test",
      displayName: "Moderator",
      role: "MODERATOR",
      active: true,
      assignedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    superAdminDb.collection("app_settings").doc("global").set({
      registrationEnabled: true,
      messagingEnabled: true,
      audioCallingEnabled: true,
      videoCallingEnabled: true,
      groupCallingEnabled: true,
      maxUploadSizeMb: 50,
      allowedFileTypes: ["image", "video", "audio", "pdf", "document"],
      defaultAutoDeleteSeconds: 0,
      recordingEnabled: true,
      recordingRetentionDays: 30,
      storageLimitGb: 50,
      maintenanceMode: false,
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: ts,
    })
  );

  // 2. ADMIN CANNOT assign SUPER_ADMIN, but CAN assign SUPPORT
  await assertFails(
    adminDb.collection("admins").doc("other_uid").set({
      uid: "other_uid",
      email: "other@nexora.test",
      role: "SUPER_ADMIN",
      active: true,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("admins").doc(SUPPORT_UID).set({
      uid: SUPPORT_UID,
      email: "support@nexora.test",
      role: "SUPPORT",
      active: true,
      createdAt: ts,
    })
  );

  // 3. CONTENT_REVIEWER CAN read messages (including collectionGroup) & call recordings, CANNOT modify app_settings or admin roles
  await assertSucceeds(reviewerDb.collection("chats").doc("chat_ab").collection("messages").get());
  await assertSucceeds(reviewerDb.collectionGroup("messages").get());
  await assertSucceeds(reviewerDb.collection("call_recordings").get());
  await assertFails(reviewerDb.collection("app_settings").doc("global").update({ maintenanceMode: true, updatedAt: nowPast() }));
  await assertFails(
    reviewerDb.collection("admins").doc("x").set({
      uid: "x",
      email: "x@test.com",
      role: "SUPPORT",
      active: true,
      createdAt: ts,
    })
  );

  // 4. MODERATOR CAN read/moderate messages, CANNOT read call_recordings or change app_settings
  await assertSucceeds(modDb.collection("chats").doc("chat_ab").collection("messages").get());
  await assertFails(modDb.collection("call_recordings").get());
  await assertFails(modDb.collection("app_settings").doc("global").update({ maintenanceMode: true, updatedAt: nowPast() }));

  // 5. SUPPORT CANNOT read private messages (direct or collectionGroup) or call_recordings, CAN read users & audit_logs
  await assertSucceeds(supportDb.collection("users").get());
  await assertFails(supportDb.collection("chats").doc("chat_ab").collection("messages").get());
  await assertFails(supportDb.collectionGroup("messages").get());
  await assertFails(supportDb.collection("call_recordings").get());
  await assertFails(aliceDb.collectionGroup("messages").get());

  // 6. Audit logs are append-only (no update/delete), deletion_logs is backend-only for writes
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("log_1").set({
      adminUid: ADMIN_UID,
      adminEmail: "admin@test.com",
      adminRole: "ADMIN",
      action: "VIEW_CHAT",
      targetType: "CHAT",
      targetId: "chat_ab",
      reason: "Policy check",
      result: "SUCCESS",
      createdAt: ts,
    })
  );
  await assertFails(adminDb.collection("audit_logs").doc("log_1").delete());
  await assertFails(adminDb.collection("deletion_logs").doc("del_1").set({ itemType: "MESSAGE", itemId: "m1", hadStorageObject: false, deletedAt: ts }));
  await assertFails(aliceDb.collection("audit_logs").get());
});

test("App Settings enforcement: registrationEnabled=false and messagingEnabled=false enforced in rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: "shoriful.k.c@gmail.com",
    email_verified: true,
    adminRole: "SUPER_ADMIN",
  }).firestore();
  const ts = nowPast();

  await assertSucceeds(
    superAdminDb.collection("app_settings").doc("global").set({
      registrationEnabled: false,
      messagingEnabled: false,
      audioCallingEnabled: true,
      videoCallingEnabled: true,
      groupCallingEnabled: true,
      maxUploadSizeMb: 25,
      allowedFileTypes: ["image"],
      defaultAutoDeleteSeconds: 300,
      recordingEnabled: true,
      recordingRetentionDays: 30,
      storageLimitGb: 50,
      maintenanceMode: false,
      updatedBy: SUPER_ADMIN_UID,
      updatedAt: ts,
    })
  );

  // New user registration fails when registrationEnabled == false
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_1",
      online: true,
      discoverable: true,
      showOnlineStatus: true,
      showLastSeen: true,
      readReceiptsEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Even with existing chat, sending messages fails when messagingEnabled == false
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("chats").doc("chat_ab").set({
      chatType: "DIRECT",
      title: "",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      typingUids: [],
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertFails(
    aliceDb.collection("chats").doc("chat_ab").collection("messages").doc("m_blocked").set({
      chatId: "chat_ab",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Blocked while messaging disabled",
      reactions: {},
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      deletedForEveryone: false,
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Admin Integrations (LiveKit secrets) isolation, unlimitedStorage setting & admin purge deletes", async () => {
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: "shoriful.k.c@gmail.com",
    email_verified: true,
    adminRole: "SUPER_ADMIN",
  }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { adminRole: "ADMIN" }).firestore();
  const modDb = testEnv.authenticatedContext(MOD_UID, { adminRole: "MODERATOR" }).firestore();
  const supportDb = testEnv.authenticatedContext(SUPPORT_UID, { adminRole: "SUPPORT" }).firestore();
  const reviewerDb = testEnv.authenticatedContext(REVIEWER_UID, { adminRole: "CONTENT_REVIEWER" }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = nowPast();

  // SUPER_ADMIN can create LiveKit integration config
  await assertSucceeds(
    superAdminDb.collection("admin_integrations").doc("livekit").set({
      integrationType: "LIVEKIT",
      livekitUrl: "wss://nexora-demo.livekit.cloud",
      livekitApiKey: "APIkey123",
      livekitApiSecret: "superSecretValueXYZ",
      livekitEnabled: true,
      functionsRegion: "us-central1",
      updatedBy: SUPER_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // ADMIN can read & update LiveKit integration config (preserving createdAt)
  await assertSucceeds(adminDb.collection("admin_integrations").doc("livekit").get());
  await assertSucceeds(
    adminDb.collection("admin_integrations").doc("livekit").update({
      livekitUrl: "wss://nexora-prod.livekit.cloud",
      updatedBy: ADMIN_UID,
      updatedAt: nowPast(),
    })
  );

  // Non-admins and lower roles MUST NOT read or write LiveKit secrets
  await assertFails(unauthDb.collection("admin_integrations").doc("livekit").get());
  await assertFails(aliceDb.collection("admin_integrations").doc("livekit").get());
  await assertFails(modDb.collection("admin_integrations").doc("livekit").get());
  await assertFails(supportDb.collection("admin_integrations").doc("livekit").get());
  await assertFails(reviewerDb.collection("admin_integrations").doc("livekit").get());
  await assertFails(
    aliceDb.collection("admin_integrations").doc("livekit").set({
      integrationType: "LIVEKIT",
      livekitUrl: "wss://evil.example.com",
      livekitApiKey: "k",
      livekitApiSecret: "s",
      livekitEnabled: true,
      functionsRegion: "us-central1",
      updatedBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // App settings with unlimitedStorage and livekitConfigured (no secrets)
  await assertSucceeds(
    adminDb.collection("app_settings").doc("global").set({
      registrationEnabled: true,
      messagingEnabled: true,
      audioCallingEnabled: true,
      videoCallingEnabled: true,
      groupCallingEnabled: true,
      maxUploadSizeMb: 100,
      allowedFileTypes: ["image", "video", "audio", "pdf", "document"],
      defaultAutoDeleteSeconds: 0,
      recordingEnabled: true,
      recordingRetentionDays: 30,
      storageLimitGb: 50,
      unlimitedStorage: true,
      livekitConfigured: true,
      livekitPublicWsUrl: "wss://nexora-prod.livekit.cloud",
      maintenanceMode: false,
      updatedBy: ADMIN_UID,
      updatedAt: ts,
    })
  );

  // Seed chat, message, call, media, recording and verify SUPER_ADMIN can purge all of them
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("chats").doc("c1").set({
      chatType: "DIRECT",
      title: "",
      createdBy: ALICE_UID,
      memberUids: [ALICE_UID, BOB_UID],
      adminUids: [ALICE_UID, BOB_UID],
      typingUids: [],
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("chats").doc("c1").collection("messages").doc("msg1").set({
      chatId: "c1",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Hello",
      reactions: {},
      deliveredTo: [ALICE_UID],
      readBy: [ALICE_UID],
      deletedForEveryone: false,
      autoDeleteSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("calls").doc("call1").set({
      chatId: "c1",
      callType: "AUDIO",
      groupCall: false,
      roomName: "nexora_call1",
      callerId: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      joinedUids: [ALICE_UID],
      status: "ENDED",
      qualityPreset: "AUTO",
      recordingConsent: {},
      recordingStatus: "NONE",
      durationSeconds: 12,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("media_metadata").doc("med1").set({
      chatId: "c1",
      messageId: "msg1",
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      mediaType: "IMAGE",
      fileName: "a.jpg",
      mimeType: "image/jpeg",
      sizeBytes: 100,
      storagePath: "chat_media/c1/a.jpg",
      downloadUrl: "https://example.com/a.jpg",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("call_recordings").doc("rec1").set({
      callId: "call1",
      callType: "AUDIO",
      roomName: "nexora_call1",
      participantUids: [ALICE_UID, BOB_UID],
      consentedUids: [ALICE_UID, BOB_UID],
      storagePath: "recordings/call1/r.mp4",
      durationSeconds: 12,
      retentionDays: 30,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    });
  });

  await assertSucceeds(superAdminDb.collection("chats").doc("c1").collection("messages").doc("msg1").delete());
  await assertSucceeds(superAdminDb.collection("chats").doc("c1").delete());
  await assertSucceeds(superAdminDb.collection("calls").doc("call1").delete());
  await assertSucceeds(superAdminDb.collection("media_metadata").doc("med1").delete());
  await assertSucceeds(superAdminDb.collection("call_recordings").doc("rec1").delete());
  await assertFails(aliceDb.collection("calls").doc("call1").delete());
});

test("Call WebRTC P2P signals: participant isolation, SDP/ICE validation, and admin purge", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID, {
    email: "shoriful.k.c@gmail.com",
    email_verified: true,
    adminRole: "SUPER_ADMIN",
  }).firestore();
  const ts = nowPast();

  // Alice starts a call with Bob
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_p2p_1").set({
      chatId: "dm_alice_bob",
      callType: "AUDIO",
      groupCall: false,
      roomName: "nexora_call_p2p_1",
      callerId: ALICE_UID,
      callerName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      joinedUids: [ALICE_UID],
      status: "RINGING",
      qualityPreset: "AUTO",
      recordingConsent: {},
      recordingStatus: "NONE",
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice can write OFFER & ICE signals; Bob can query & respond with ANSWER
  await assertSucceeds(
    aliceDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_offer_1").set({
      callId: "call_p2p_1",
      senderId: ALICE_UID,
      targetId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      signalType: "OFFER",
      sdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      epoch: 0,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_p2p_1").collection("signals")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_ice_1").set({
      callId: "call_p2p_1",
      senderId: BOB_UID,
      targetId: ALICE_UID,
      participantUids: [ALICE_UID, BOB_UID],
      signalType: "ICE",
      candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 54321 typ host",
      sdpMid: "0",
      sdpMLineIndex: 0,
      epoch: 0,
      createdAt: ts,
    })
  );

  // Signals are immutable (no update), senderId spoofing denied, non-participant Charlie denied, unauth denied
  await assertFails(
    aliceDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_offer_1").update({ sdp: "tampered" })
  );
  await assertFails(
    bobDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_spoof").set({
      callId: "call_p2p_1",
      senderId: ALICE_UID,
      targetId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      signalType: "ANSWER",
      sdp: "v=0",
      createdAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_offer_1").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_c").set({
      callId: "call_p2p_1",
      senderId: CHARLIE_UID,
      targetId: ALICE_UID,
      participantUids: [ALICE_UID, CHARLIE_UID],
      signalType: "OFFER",
      sdp: "v=0",
      createdAt: ts,
    })
  );
  await assertFails(unauthDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_offer_1").get());

  // Super Admin can purge signals cleanly
  await assertSucceeds(superAdminDb.collection("calls").doc("call_p2p_1").collection("signals").doc("sig_offer_1").delete());
});


