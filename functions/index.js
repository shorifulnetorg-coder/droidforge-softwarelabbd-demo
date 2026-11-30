const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
const { AccessToken, EgressClient, EncodedFileOutput, EncodedFileType } = require("livekit-server-sdk");

admin.initializeApp();

const DATABASE_ID = "ai-studio-android-nexoraco-94a81f0e-4e1d-4a00-accd-7fc6d2a39e1c";
const db = admin.firestore(DATABASE_ID);

const PRIMARY_SUPER_ADMIN_EMAIL = "shoriful.k.c@gmail.com";
const VALID_ROLES = ["SUPER_ADMIN", "ADMIN", "MODERATOR", "SUPPORT", "CONTENT_REVIEWER"];

const DEFAULT_SETTINGS = {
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
  unlimitedStorage: true,
  livekitConfigured: false,
  livekitPublicWsUrl: "",
  maintenanceMode: false,
};

async function getLiveKitConfig() {
  const envUrl = (process.env.LIVEKIT_URL || "").trim();
  const envKey = (process.env.LIVEKIT_API_KEY || "").trim();
  const envSecret = (process.env.LIVEKIT_API_SECRET || "").trim();
  if (envUrl && envKey && envSecret) {
    return { url: envUrl, apiKey: envKey, apiSecret: envSecret, source: "ENV" };
  }

  const snap = await db.collection("admin_integrations").doc("livekit").get();
  if (snap.exists) {
    const data = snap.data() || {};
    const dbUrl = String(data.livekitUrl || "").trim();
    const dbKey = String(data.livekitApiKey || "").trim();
    const dbSecret = String(data.livekitApiSecret || "").trim();
    if (data.livekitEnabled !== false && dbUrl && dbKey && dbSecret) {
      return { url: dbUrl, apiKey: dbKey, apiSecret: dbSecret, source: "ADMIN_PANEL" };
    }
  }

  throw new HttpsError(
    "failed-precondition",
    "LiveKit server credentials (LIVEKIT_URL, LIVEKIT_API_KEY, LIVEKIT_API_SECRET) are not configured. Configure them in Admin Panel -> Setup & Cache."
  );
}

async function getAppSettings() {
  const snap = await db.collection("app_settings").doc("global").get();
  if (!snap.exists) return DEFAULT_SETTINGS;
  return { ...DEFAULT_SETTINGS, ...snap.data() };
}

/**
 * Resolves the trusted server-side Admin role from Firebase Auth token + /admins/{uid}.
 * Never trusts client-supplied role parameters.
 */
async function resolveVerifiedAdminRole(auth) {
  if (!auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  if (auth.token?.email_verified === true && auth.token?.email === PRIMARY_SUPER_ADMIN_EMAIL) {
    return "SUPER_ADMIN";
  }
  const adminSnap = await db.collection("admins").doc(auth.uid).get();
  if (adminSnap.exists) {
    const data = adminSnap.data();
    if (data?.active === true && VALID_ROLES.includes(data.role)) {
      return data.role;
    }
  }
  const claimRole = auth.token?.adminRole;
  if (typeof claimRole === "string" && VALID_ROLES.includes(claimRole)) {
    return claimRole;
  }
  return null;
}

async function writeAuditLog({
  adminUid,
  adminEmail = "",
  adminRole,
  action,
  targetType,
  targetId,
  reason = "",
  result = "SUCCESS",
  details = "",
}) {
  await db.collection("audit_logs").add({
    adminUid,
    adminEmail,
    adminRole: adminRole || "SUPPORT",
    action,
    targetType,
    targetId: String(targetId || ""),
    reason: String(reason || "").slice(0, 500),
    result,
    details: String(details || "").slice(0, 1000),
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
}

async function requireAdminWithRoles(auth, allowedRoles, action, targetType, targetId) {
  const role = await resolveVerifiedAdminRole(auth);
  if (!role) {
    throw new HttpsError("permission-denied", "Admin authorization required.");
  }
  if (!allowedRoles.includes(role)) {
    await writeAuditLog({
      adminUid: auth.uid,
      adminEmail: auth.token?.email || "",
      adminRole: role,
      action,
      targetType,
      targetId,
      reason: `Role ${role} attempted restricted action`,
      result: "DENIED",
    });
    throw new HttpsError("permission-denied", `Role ${role} is not permitted for ${action}.`);
  }
  return role;
}

/**
 * Syncs verified Admin Custom Claims into Firebase Auth token so Firestore, Storage, and RTDB rules stay synchronized.
 */
exports.syncMyAdminClaims = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const uid = request.auth.uid;
  const email = request.auth.token?.email || "";
  const verified = request.auth.token?.email_verified === true;
  let role = null;

  if (verified && email === PRIMARY_SUPER_ADMIN_EMAIL) {
    role = "SUPER_ADMIN";
    const adminRef = db.collection("admins").doc(uid);
    const snap = await adminRef.get();
    if (!snap.exists) {
      await adminRef.set({
        uid,
        email,
        displayName: request.auth.token?.name || "Super Admin",
        role: "SUPER_ADMIN",
        active: true,
        assignedBy: "SYSTEM",
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }
  } else {
    const snap = await db.collection("admins").doc(uid).get();
    if (snap.exists && snap.data()?.active === true && VALID_ROLES.includes(snap.data()?.role)) {
      role = snap.data().role;
    }
  }

  if (role) {
    await admin.auth().setCustomUserClaims(uid, { isAdmin: true, adminRole: role });
    return { isAdmin: true, adminRole: role };
  } else {
    await admin.auth().setCustomUserClaims(uid, { isAdmin: false, adminRole: null });
    return { isAdmin: false, adminRole: null };
  }
});

/**
 * Assigns or updates an Admin role and updates Firebase Auth Custom Claims server-side.
 */
exports.adminAssignRole = onCall(async (request) => {
  const { targetUid, targetEmail, targetDisplayName, role, active = true, reason = "" } = request.data || {};
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN"],
    "ASSIGN_ADMIN_ROLE",
    "ADMIN",
    targetUid
  );

  if (!targetUid || typeof targetUid !== "string") {
    throw new HttpsError("invalid-argument", "targetUid is required.");
  }
  if (!VALID_ROLES.includes(role)) {
    throw new HttpsError("invalid-argument", "Invalid admin role.");
  }
  if (role === "SUPER_ADMIN" && callerRole !== "SUPER_ADMIN") {
    await writeAuditLog({
      adminUid: request.auth.uid,
      adminEmail: request.auth.token?.email || "",
      adminRole: callerRole,
      action: "ASSIGN_SUPER_ADMIN_ROLE",
      targetType: "ADMIN",
      targetId: targetUid,
      reason: "Non-Super Admin tried assigning SUPER_ADMIN",
      result: "DENIED",
    });
    throw new HttpsError("permission-denied", "Only SUPER_ADMIN can assign SUPER_ADMIN.");
  }

  await db.collection("admins").doc(targetUid).set(
    {
      uid: targetUid,
      email: String(targetEmail || `${targetUid}@nexora.local`).slice(0, 200),
      displayName: String(targetDisplayName || "Admin User").slice(0, 80),
      role,
      active: Boolean(active),
      assignedBy: request.auth.uid,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await admin.auth().setCustomUserClaims(targetUid, {
    isAdmin: Boolean(active),
    adminRole: Boolean(active) ? role : null,
  });

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: "ASSIGN_ADMIN_ROLE",
    targetType: "ADMIN",
    targetId: targetUid,
    reason: reason || `Role set to ${role} (active=${Boolean(active)})`,
    result: "SUCCESS",
  });

  return { success: true, targetUid, role, active: Boolean(active) };
});

/**
 * Updates global Admin app settings and logs the change.
 */
exports.adminUpdateAppSettings = onCall(async (request) => {
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN"],
    "UPDATE_APP_SETTINGS",
    "APP_SETTINGS",
    "global"
  );
  const input = request.data || {};
  const payload = {
    registrationEnabled: Boolean(input.registrationEnabled ?? true),
    messagingEnabled: Boolean(input.messagingEnabled ?? true),
    audioCallingEnabled: Boolean(input.audioCallingEnabled ?? true),
    videoCallingEnabled: Boolean(input.videoCallingEnabled ?? true),
    groupCallingEnabled: Boolean(input.groupCallingEnabled ?? true),
    maxUploadSizeMb: Math.max(1, Math.min(500, Number(input.maxUploadSizeMb || 50))),
    allowedFileTypes: Array.isArray(input.allowedFileTypes)
      ? input.allowedFileTypes.slice(0, 20).map(String)
      : DEFAULT_SETTINGS.allowedFileTypes,
    defaultAutoDeleteSeconds: Math.max(0, Math.min(31536000, Number(input.defaultAutoDeleteSeconds || 0))),
    recordingEnabled: Boolean(input.recordingEnabled ?? true),
    recordingRetentionDays: Math.max(1, Math.min(365, Number(input.recordingRetentionDays || 30))),
    storageLimitGb: Math.max(1, Math.min(100000, Number(input.storageLimitGb || 50))),
    unlimitedStorage: Boolean(input.unlimitedStorage ?? true),
    turnServerUrl: String(input.turnServerUrl || "").trim().slice(0, 300),
    turnUsername: String(input.turnUsername || "").trim().slice(0, 128),
    turnCredential: String(input.turnCredential || "").trim().slice(0, 256),
    maintenanceMode: Boolean(input.maintenanceMode ?? false),
    updatedBy: request.auth.uid,
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  };

  await db.collection("app_settings").doc("global").set(payload, { merge: true });
  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: "UPDATE_APP_SETTINGS",
    targetType: "APP_SETTINGS",
    targetId: "global",
    reason: input.reason || "Updated system policy settings",
    result: "SUCCESS",
  });

  return { success: true };
});

/**
 * Moderates a user account (suspend / activate) with server-side RBAC + audit log.
 */
exports.adminModerateUser = onCall(async (request) => {
  const { targetUid, suspended, reason = "" } = request.data || {};
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN", "MODERATOR"],
    "MODERATE_USER",
    "USER",
    targetUid
  );
  if (!targetUid || typeof targetUid !== "string") {
    throw new HttpsError("invalid-argument", "targetUid is required.");
  }

  await db.collection("users").doc(targetUid).update({
    suspended: Boolean(suspended),
    suspendedReason: Boolean(suspended) ? String(reason || "Policy violation").slice(0, 300) : "",
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: suspended ? "SUSPEND_USER" : "ACTIVATE_USER",
    targetType: "USER",
    targetId: targetUid,
    reason: reason || (suspended ? "User suspended" : "User activated"),
    result: "SUCCESS",
  });

  return { success: true };
});

/**
 * Trusted backend endpoint for Admin chat content access (excludes expired messages, logs access in audit_logs).
 */
exports.adminGetChatContent = onCall(async (request) => {
  const { chatId, reason = "Admin review" } = request.data || {};
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN", "MODERATOR", "CONTENT_REVIEWER"],
    "VIEW_CHAT_CONTENT",
    "CHAT",
    chatId
  );
  if (!chatId || typeof chatId !== "string") {
    throw new HttpsError("invalid-argument", "chatId is required.");
  }

  const nowMillis = Date.now();
  const snap = await db
    .collection("chats")
    .doc(chatId)
    .collection("messages")
    .orderBy("createdAt", "desc")
    .limit(200)
    .get();

  const messages = [];
  for (const doc of snap.docs) {
    const data = doc.data();
    if (data.expiresAt && data.expiresAt.toMillis() <= nowMillis) {
      continue; // Never expose expired messages
    }
    messages.push({ id: doc.id, ...data });
  }

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: "VIEW_CHAT_CONTENT",
    targetType: "CHAT",
    targetId: chatId,
    reason,
    result: "SUCCESS",
    details: `Returned ${messages.length} non-expired messages`,
  });

  return { messages };
});

/**
 * Trusted backend endpoint for Admin call recording playback & authorized download.
 * Generates a short-lived signed URL and records access in audit_logs.
 */
exports.adminGetRecordingAccess = onCall(async (request) => {
  const { recordingId, mode = "PLAYBACK", reason = "Authorized review" } = request.data || {};
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN", "CONTENT_REVIEWER"],
    mode === "DOWNLOAD" ? "DOWNLOAD_RECORDING" : "PLAYBACK_RECORDING",
    "CALL_RECORDING",
    recordingId
  );
  if (!recordingId || typeof recordingId !== "string") {
    throw new HttpsError("invalid-argument", "recordingId is required.");
  }

  const recSnap = await db.collection("call_recordings").doc(recordingId).get();
  if (!recSnap.exists) {
    throw new HttpsError("not-found", "Recording not found.");
  }
  const rec = recSnap.data();
  if (rec.status !== "ACTIVE" || (rec.expiresAt && rec.expiresAt.toMillis() <= Date.now())) {
    throw new HttpsError("failed-precondition", "Recording has expired or been deleted.");
  }

  let accessUrl = rec.playbackUrl || "";
  if (rec.storagePath) {
    try {
      const [signedUrl] = await admin
        .storage()
        .bucket()
        .file(rec.storagePath)
        .getSignedUrl({
          action: "read",
          expires: Date.now() + 15 * 60 * 1000,
        });
      accessUrl = signedUrl;
    } catch (err) {
      console.warn("Signed URL fallback to playbackUrl:", err.message);
    }
  }

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: mode === "DOWNLOAD" ? "DOWNLOAD_RECORDING" : "PLAYBACK_RECORDING",
    targetType: "CALL_RECORDING",
    targetId: recordingId,
    reason,
    result: "SUCCESS",
  });

  return { accessUrl };
});

/**
 * Admin content deletion endpoint (messages, media_metadata, or call recordings).
 */
exports.adminDeleteContent = onCall(async (request) => {
  const { targetType, chatId, targetId, storagePath = "", reason = "Admin moderation" } = request.data || {};
  const allowedRoles = targetType === "CALL_RECORDING"
    ? ["SUPER_ADMIN", "ADMIN", "CONTENT_REVIEWER"]
    : ["SUPER_ADMIN", "ADMIN", "MODERATOR", "CONTENT_REVIEWER"];

  const callerRole = await requireAdminWithRoles(
    request.auth,
    allowedRoles,
    `DELETE_${targetType || "CONTENT"}`,
    targetType || "CONTENT",
    targetId
  );

  const bucket = admin.storage().bucket();
  if (storagePath) {
    try {
      await bucket.file(storagePath).delete({ ignoreNotFound: true });
    } catch (err) {
      console.warn("Storage delete warning:", err.message);
    }
  }

  if (targetType === "MESSAGE" && chatId && targetId) {
    await db.collection("chats").doc(chatId).collection("messages").doc(targetId).delete();
  } else if (targetType === "MEDIA" && targetId) {
    await db.collection("media_metadata").doc(targetId).delete();
  } else if (targetType === "CALL_RECORDING" && targetId) {
    await db.collection("call_recordings").doc(targetId).update({
      status: "DELETED",
      playbackUrl: "",
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  } else {
    throw new HttpsError("invalid-argument", "Invalid targetType or targetId.");
  }

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: `DELETE_${targetType}`,
    targetType,
    targetId,
    reason,
    result: "SUCCESS",
  });

  return { success: true };
});

/**
 * Generates a short-lived LiveKit SFU access token for an authenticated call participant.
 * Enforces Admin Global App Settings (calling toggles & maintenance mode).
 */
exports.generateLiveKitToken = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const { callId } = request.data || {};
  if (!callId || typeof callId !== "string") {
    throw new HttpsError("invalid-argument", "callId is required.");
  }

  const settings = await getAppSettings();
  if (settings.maintenanceMode) {
    throw new HttpsError("unavailable", "Nexora Connect is currently in maintenance mode.");
  }

  const callDoc = await db.collection("calls").doc(callId).get();
  if (!callDoc.exists) {
    throw new HttpsError("not-found", "Call session not found.");
  }

  const callData = callDoc.data();
  const uid = request.auth.uid;
  if (!Array.isArray(callData.participantUids) || !callData.participantUids.includes(uid)) {
    throw new HttpsError("permission-denied", "User is not a participant in this call.");
  }
  if (callData.callType === "AUDIO" && !settings.audioCallingEnabled) {
    throw new HttpsError("failed-precondition", "Audio calling is disabled by Administrator.");
  }
  if (callData.callType === "VIDEO" && !settings.videoCallingEnabled) {
    throw new HttpsError("failed-precondition", "Video calling is disabled by Administrator.");
  }
  if (callData.groupCall && !settings.groupCallingEnabled) {
    throw new HttpsError("failed-precondition", "Group calling is disabled by Administrator.");
  }

  const { url, apiKey, apiSecret } = await getLiveKitConfig();
  const token = new AccessToken(apiKey, apiSecret, {
    identity: uid,
    name: request.auth.token.name || uid,
    ttl: "2h",
  });

  token.addGrant({
    roomJoin: true,
    room: callData.roomName,
    canPublish: true,
    canSubscribe: true,
    canPublishData: true,
  });

  return {
    token: await token.toJwt(),
    wsUrl: url,
    roomName: callData.roomName,
  };
});

/**
 * Consent-verified LiveKit Egress call recording controller.
 * Enforces Global recording toggle, retention policy, and unanimous participant consent.
 */
exports.manageCallRecording = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const { callId, action } = request.data || {};
  if (!callId || !["START", "STOP"].includes(action)) {
    throw new HttpsError("invalid-argument", "Valid callId and action (START|STOP) are required.");
  }

  const settings = await getAppSettings();
  const callRef = db.collection("calls").doc(callId);
  const callSnap = await callRef.get();
  if (!callSnap.exists) {
    throw new HttpsError("not-found", "Call not found.");
  }

  const call = callSnap.data();
  const uid = request.auth.uid;
  if (!Array.isArray(call.participantUids) || !call.participantUids.includes(uid)) {
    throw new HttpsError("permission-denied", "Not a call participant.");
  }

  const { url, apiKey, apiSecret } = await getLiveKitConfig();
  const egressClient = new EgressClient(url, apiKey, apiSecret);

  if (action === "START") {
    if (!settings.recordingEnabled) {
      throw new HttpsError("failed-precondition", "Call recording is disabled by Administrator.");
    }
    const joined = Array.isArray(call.joinedUids) ? call.joinedUids : [];
    const consentMap = call.recordingConsent || {};
    const allConsented =
      joined.length >= 1 &&
      joined.every((participantUid) => consentMap[participantUid] === "GRANTED");

    if (!allConsented) {
      throw new HttpsError(
        "failed-precondition",
        "Explicit recording consent is required from every active participant before starting recording."
      );
    }

    const storagePath = `recordings/${callId}/${Date.now()}.mp4`;
    const fileOutput = new EncodedFileOutput({
      fileType: EncodedFileType.MP4,
      filepath: storagePath,
    });

    const egressInfo = await egressClient.startRoomCompositeEgress(
      call.roomName,
      { file: fileOutput },
      { layout: "grid" }
    );

    await callRef.update({
      recordingStatus: "RECORDING",
      egressId: egressInfo.egressId,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    const retentionDays = Math.max(1, Math.min(365, Number(settings.recordingRetentionDays || 30)));
    const expiresAt = admin.firestore.Timestamp.fromDate(
      new Date(Date.now() + retentionDays * 24 * 60 * 60 * 1000)
    );

    await db.collection("call_recordings").doc(egressInfo.egressId).set({
      callId,
      callType: call.callType || "AUDIO",
      roomName: call.roomName,
      participantUids: call.participantUids,
      consentedUids: joined,
      storagePath,
      durationSeconds: 0,
      retentionDays,
      expiresAt,
      status: "ACTIVE",
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { recordingStatus: "RECORDING", egressId: egressInfo.egressId };
  }

  if (call.egressId) {
    try {
      await egressClient.stopEgress(call.egressId);
    } catch (err) {
      console.warn("Egress stop warning:", err.message);
    }
  }

  await callRef.update({
    recordingStatus: "STOPPED",
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return { recordingStatus: "STOPPED" };
});

/**
 * Scheduled cleanup (every 1 minute) for backend-enforced Automatic Message Delete,
 * expired MediaMetadata, and expired Call Recordings retention enforcement.
 * Retains ONLY non-content deletion audit metadata in /deletion_logs (no hidden content copies).
 */
exports.cleanupExpiredContent = onSchedule("every 1 minutes", async () => {
  const now = admin.firestore.Timestamp.now();
  const bucket = admin.storage().bucket();

  // 1. Delete expired messages across all chats
  const expiredMsgsSnap = await db
    .collectionGroup("messages")
    .where("expiresAt", "<=", now)
    .limit(200)
    .get();

  const batch = db.batch();
  for (const doc of expiredMsgsSnap.docs) {
    const data = doc.data();
    let hadStorage = false;
    if (data.storagePath) {
      hadStorage = true;
      try {
        await bucket.file(data.storagePath).delete({ ignoreNotFound: true });
      } catch (err) {
        console.error(`Failed deleting storage object ${data.storagePath}:`, err);
      }
    }
    batch.delete(doc.ref);
    const delRef = db.collection("deletion_logs").doc();
    batch.set(delRef, {
      itemType: "MESSAGE",
      itemId: doc.id,
      chatId: data.chatId || "",
      hadStorageObject: hadStorage,
      expiredAt: data.expiresAt || now,
      deletedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }

  // 2. Delete expired media_metadata documents & orphaned storage objects
  const expiredMediaSnap = await db
    .collection("media_metadata")
    .where("expiresAt", "<=", now)
    .limit(200)
    .get();

  for (const doc of expiredMediaSnap.docs) {
    const m = doc.data();
    let hadStorage = false;
    if (m.storagePath) {
      hadStorage = true;
      try {
        await bucket.file(m.storagePath).delete({ ignoreNotFound: true });
      } catch (err) {
        console.error(`Failed deleting media storage object ${m.storagePath}:`, err);
      }
    }
    batch.delete(doc.ref);
    const delRef = db.collection("deletion_logs").doc();
    batch.set(delRef, {
      itemType: "MEDIA",
      itemId: doc.id,
      chatId: m.chatId || "",
      hadStorageObject: hadStorage,
      expiredAt: m.expiresAt || now,
      deletedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }

  if (!expiredMsgsSnap.empty || !expiredMediaSnap.empty) {
    await batch.commit();
  }

  // 3. Enforce call recording retention deletion policy
  const expiredRecsSnap = await db
    .collection("call_recordings")
    .where("status", "==", "ACTIVE")
    .where("expiresAt", "<=", now)
    .limit(50)
    .get();

  for (const doc of expiredRecsSnap.docs) {
    const rec = doc.data();
    let hadStorage = false;
    if (rec.storagePath) {
      hadStorage = true;
      try {
        await bucket.file(rec.storagePath).delete({ ignoreNotFound: true });
      } catch (err) {
        console.error(`Failed deleting recording ${rec.storagePath}:`, err);
      }
    }
    await doc.ref.update({
      status: "DELETED",
      playbackUrl: admin.firestore.FieldValue.delete(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
    await db.collection("deletion_logs").add({
      itemType: "CALL_RECORDING",
      itemId: doc.id,
      chatId: rec.callId || "",
      hadStorageObject: hadStorage,
      expiredAt: rec.expiresAt || now,
      deletedAt: admin.firestore.FieldValue.serverTimestamp(),
    });
  }
});

/**
 * Sends FCM push notification on new chat message.
 */
exports.onNewMessageNotify = onDocumentCreated(
  {
    document: "chats/{chatId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;

    const recipients = (message.memberUids || []).filter((uid) => uid !== message.senderId);
    for (const uid of recipients) {
      const settingsSnap = await db
        .collection("users")
        .doc(uid)
        .collection("private")
        .doc("config")
        .get();
      const settings = settingsSnap.data();
      if (!settings?.notificationsEnabled || !settings?.fcmToken) continue;
      if (Array.isArray(settings.blockedUids) && settings.blockedUids.includes(message.senderId)) {
        continue;
      }

      await admin.messaging().send({
        token: settings.fcmToken,
        notification: {
          title: message.senderName || "Nexora Connect",
          body: message.messageType === "TEXT" ? message.text : `Sent a ${message.messageType.toLowerCase()}`,
        },
        data: {
          type: "MESSAGE",
          chatId: message.chatId,
          senderId: message.senderId,
        },
      });
    }
  }
);

/**
 * Sends high-priority FCM push notification on incoming call.
 */
exports.onIncomingCallNotify = onDocumentCreated(
  {
    document: "calls/{callId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const call = event.data?.data();
    if (!call || call.status !== "RINGING") return;

    const recipients = (call.participantUids || []).filter((uid) => uid !== call.callerId);
    for (const uid of recipients) {
      const settingsSnap = await db
        .collection("users")
        .doc(uid)
        .collection("private")
        .doc("config")
        .get();
      const settings = settingsSnap.data();
      if (!settings?.notificationsEnabled || !settings?.fcmToken) continue;
      if (Array.isArray(settings.blockedUids) && settings.blockedUids.includes(call.callerId)) {
        continue;
      }

      await admin.messaging().send({
        token: settings.fcmToken,
        android: { priority: "high" },
        notification: {
          title: `Incoming ${call.callType === "VIDEO" ? "Video" : "Audio"} Call`,
          body: `${call.callerName} is calling on Nexora Connect`,
        },
        data: {
          type: "CALL",
          callId: event.params.callId,
          callType: call.callType,
          callerName: call.callerName,
        },
      });
    }
  }
);

/**
 * Admin-only callable to save LiveKit credentials inside /admin_integrations/livekit
 * and update non-secret public LiveKit status in /app_settings/global.
 */
exports.adminSaveLiveKitConfig = onCall(async (request) => {
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN"],
    "SAVE_LIVEKIT_CONFIG",
    "ADMIN_INTEGRATION",
    "livekit"
  );
  const input = request.data || {};
  const livekitUrl = String(input.livekitUrl || "").trim().slice(0, 300);
  const livekitApiKey = String(input.livekitApiKey || "").trim().slice(0, 128);
  const livekitApiSecret = String(input.livekitApiSecret || "").trim().slice(0, 256);
  const livekitEnabled = Boolean(input.livekitEnabled ?? true);
  const functionsRegion = String(input.functionsRegion || "us-central1").trim().slice(0, 64) || "us-central1";

  await db.collection("admin_integrations").doc("livekit").set(
    {
      integrationType: "LIVEKIT",
      livekitUrl,
      livekitApiKey,
      livekitApiSecret,
      livekitEnabled,
      functionsRegion,
      updatedBy: request.auth.uid,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  const configured = Boolean(livekitEnabled && livekitUrl && livekitApiKey && livekitApiSecret);
  await db.collection("app_settings").doc("global").set(
    {
      livekitConfigured: configured,
      livekitPublicWsUrl: livekitUrl,
      updatedBy: request.auth.uid,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: "SAVE_LIVEKIT_CONFIG",
    targetType: "ADMIN_INTEGRATION",
    targetId: "livekit",
    reason: configured ? "Configured LiveKit SFU transport via Admin Panel" : "Cleared/disabled LiveKit config",
    result: "SUCCESS",
  });

  return { success: true, configured };
});

/**
 * Admin-only callable to verify Cloud Functions availability and test LiveKit JWT token signing.
 */
exports.adminTestLiveKitSetup = onCall(async (request) => {
  await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN"],
    "TEST_LIVEKIT_SETUP",
    "ADMIN_INTEGRATION",
    "livekit"
  );
  const { url, apiKey, apiSecret, source } = await getLiveKitConfig();
  const testToken = new AccessToken(apiKey, apiSecret, {
    identity: request.auth.uid,
    name: request.auth.token?.name || "Nexora Admin Probe",
    ttl: "5m",
  });
  testToken.addGrant({
    roomJoin: true,
    room: "nexora_health_probe",
    canPublish: true,
    canSubscribe: true,
  });
  const jwt = await testToken.toJwt();
  return {
    ok: Boolean(jwt && url),
    source,
    wsUrl: url,
    tokenIssued: Boolean(jwt),
  };
});

/**
 * Admin-only system cache & history purge endpoint.
 * Deletes user messages, chat threads, call history, indexed media, recordings, and Storage blobs.
 */
exports.adminPurgeCacheAndHistory = onCall(async (request) => {
  const callerRole = await requireAdminWithRoles(
    request.auth,
    ["SUPER_ADMIN", "ADMIN"],
    "PURGE_SYSTEM_CACHE_AND_HISTORY",
    "SYSTEM",
    "global"
  );

  const {
    purgeMessages = true,
    purgeChats = true,
    purgeCalls = true,
    purgeMedia = true,
    purgeRecordings = true,
    reason = "Admin system cache & history purge",
  } = request.data || {};

  const bucket = admin.storage().bucket();
  let deletedMessages = 0;
  let deletedChats = 0;
  let deletedCalls = 0;
  let deletedMedia = 0;
  let deletedRecordings = 0;

  async function deleteStorageQuietly(storagePath) {
    if (!storagePath) return;
    try {
      await bucket.file(storagePath).delete({ ignoreNotFound: true });
    } catch (err) {
      console.warn("Storage delete warning:", err.message);
    }
  }

  if (purgeMessages || purgeChats) {
    const chatsSnap = await db.collection("chats").get();
    for (const chatDoc of chatsSnap.docs) {
      if (purgeMessages) {
        while (true) {
          const msgsSnap = await chatDoc.ref.collection("messages").limit(350).get();
          if (msgsSnap.empty) break;
          const batch = db.batch();
          for (const mDoc of msgsSnap.docs) {
            const m = mDoc.data();
            if (m.storagePath) await deleteStorageQuietly(m.storagePath);
            batch.delete(mDoc.ref);
            deletedMessages += 1;
          }
          await batch.commit();
        }
      }
      if (purgeChats) {
        await chatDoc.ref.delete();
        deletedChats += 1;
      } else {
        await chatDoc.ref.update({
          lastMessageText: "",
          lastMessageType: "",
          lastMessageSenderId: "",
          typingUids: [],
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
      }
    }
  }

  if (purgeCalls) {
    while (true) {
      const callsSnap = await db.collection("calls").limit(350).get();
      if (callsSnap.empty) break;
      const batch = db.batch();
      for (const cDoc of callsSnap.docs) {
        while (true) {
          const sigSnap = await cDoc.ref.collection("signals").limit(350).get();
          if (sigSnap.empty) break;
          const sigBatch = db.batch();
          for (const sDoc of sigSnap.docs) {
            sigBatch.delete(sDoc.ref);
          }
          await sigBatch.commit();
        }
        batch.delete(cDoc.ref);
        deletedCalls += 1;
      }
      await batch.commit();
    }
  }

  if (purgeMedia) {
    while (true) {
      const mediaSnap = await db.collection("media_metadata").limit(350).get();
      if (mediaSnap.empty) break;
      const batch = db.batch();
      for (const mDoc of mediaSnap.docs) {
        const m = mDoc.data();
        if (m.storagePath) await deleteStorageQuietly(m.storagePath);
        batch.delete(mDoc.ref);
        deletedMedia += 1;
      }
      await batch.commit();
    }
  }

  if (purgeRecordings) {
    while (true) {
      const recSnap = await db.collection("call_recordings").limit(350).get();
      if (recSnap.empty) break;
      const batch = db.batch();
      for (const rDoc of recSnap.docs) {
        const r = rDoc.data();
        if (r.storagePath) await deleteStorageQuietly(r.storagePath);
        batch.delete(rDoc.ref);
        deletedRecordings += 1;
      }
      await batch.commit();
    }
  }

  await db.collection("deletion_logs").add({
    itemType: "MESSAGE",
    itemId: `bulk_${Date.now()}`,
    chatId: "ALL",
    hadStorageObject: Boolean(deletedMedia > 0 || deletedRecordings > 0),
    expiredAt: admin.firestore.Timestamp.now(),
    deletedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  await writeAuditLog({
    adminUid: request.auth.uid,
    adminEmail: request.auth.token?.email || "",
    adminRole: callerRole,
    action: "PURGE_SYSTEM_CACHE_AND_HISTORY",
    targetType: "SYSTEM",
    targetId: "all_user_history",
    reason,
    result: "SUCCESS",
    details: `msgs=${deletedMessages}, chats=${deletedChats}, calls=${deletedCalls}, media=${deletedMedia}, recordings=${deletedRecordings}`,
  });

  return {
    deletedMessages,
    deletedChats,
    deletedCalls,
    deletedMedia,
    deletedRecordings,
  };
});
