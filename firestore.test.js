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
const OP_UID = "operator_789";
const MAIN_ADMIN_UID = "uzshnyk_uid";
const LOCAL_SENDER_ID = "obs_9876abcd1234";
const SECOND_SENDER_ID = "obs_1111abcd2222";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTimestamp() {
  return new Date(Date.now() - 1000);
}

function futureTimestamp() {
  return new Date(Date.now() + 60000);
}

function validChatPayload(senderId, roomId = "general", withAttachment = false, extra = {}) {
  const payload = {
    senderId,
    senderName: "Спостерігач Київ",
    roomId,
    text: "Шахед курсом на Київ",
    createdAt: pastTimestamp(),
    ...extra,
  };
  if (withAttachment) {
    payload.attachedTargetLabel = "Бровари";
    payload.attachedThreatType = "UAV";
    payload.attachedLat = 50.51;
    payload.attachedLon = 30.79;
  }
  return payload;
}

async function seedRole(uid, role, protectedMainAdmin = false) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roles").doc(uid).set({
      uid,
      email: role === "MAIN_ADMIN" ? "makstkalenko1108@gmail.com" : `${uid}@example.com`,
      displayName: role === "MAIN_ADMIN" ? "узшник" : uid,
      role,
      protectedMainAdmin,
      updatedByUid: MAIN_ADMIN_UID,
      updatedAtMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    });
  });
}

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

test("Chat: unauthenticated user can create, reply, bounded-list, and read messages without login", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const messagesCol = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");

  await assertSucceeds(messagesCol.doc("msg_1").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", false)));
  await assertSucceeds(
    messagesCol.doc("msg_2").set(
      validChatPayload(SECOND_SENDER_ID, "kyiv", true, {
        senderRole: "USER",
        replyToMessageId: "msg_1",
        replyToSenderName: "Спостерігач Київ",
        replyToSnippet: "Шахед курсом на Київ",
        isDeleted: false,
      })
    )
  );
  await assertSucceeds(messagesCol.orderBy("createdAt", "desc").limit(100).get());
  await assertSucceeds(messagesCol.doc("msg_1").get());
});

test("Chat: rejects unbounded list, direct deletes, spoofing uzshnik/roles, and invalid payloads", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const kyivCol = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");

  await assertSucceeds(kyivCol.doc("msg_existing").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", false)));

  // Unbounded list (>100 or missing limit) rejected
  await assertFails(kyivCol.orderBy("createdAt", "desc").get());
  await assertFails(kyivCol.orderBy("createdAt", "desc").limit(101).get());

  // Regular user cannot update or hard-delete
  await assertFails(kyivCol.doc("msg_existing").update({ text: "Edited" }));
  await assertFails(
    aliceDb.collection("chat_rooms").doc("kyiv").collection("messages").doc("msg_existing").update({
      isDeleted: true,
      deletedBy: "Alice",
      text: "[Повідомлення видалено модератором]",
    })
  );
  await assertFails(kyivCol.doc("msg_existing").delete());

  // Cannot spoof узшник or elevated senderRole
  await assertFails(
    kyivCol.doc("spoof_nick").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", false, { senderName: "узшник" }))
  );
  await assertFails(
    aliceDb.collection("chat_rooms").doc("kyiv").collection("messages").doc("spoof_role").set(
      validChatPayload(LOCAL_SENDER_ID, "kyiv", false, { senderRole: "MAIN_ADMIN" })
    )
  );

  // Invalid senderId / mismatched roomId / unknown room / future timestamp
  await assertFails(kyivCol.doc("bad_sender_short").set(validChatPayload("u1", "kyiv")));
  await assertFails(kyivCol.doc("bad_room_field").set(validChatPayload(LOCAL_SENDER_ID, "general")));
  await assertFails(
    unauthDb.collection("chat_rooms").doc("unknown").collection("messages").doc("m1").set(
      validChatPayload(LOCAL_SENDER_ID, "unknown")
    )
  );
  await assertFails(
    kyivCol.doc("future_ts").set({
      ...validChatPayload(LOCAL_SENDER_ID, "kyiv"),
      createdAt: futureTimestamp(),
    })
  );
});

test("Chat moderation: operator can soft-delete/mute/ban, muted sender is blocked server-side, MAIN_ADMIN is protected", async () => {
  await seedRole(OP_UID, "OPERATOR", false);
  await seedRole(MAIN_ADMIN_UID, "MAIN_ADMIN", true);

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const opDb = testEnv.authenticatedContext(OP_UID).firestore();
  const mainAdminDb = testEnv.authenticatedContext(MAIN_ADMIN_UID, {
    email: "makstkalenko1108@gmail.com",
    email_verified: true,
  }).firestore();

  const kyivUnauth = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");
  const kyivOp = opDb.collection("chat_rooms").doc("kyiv").collection("messages");
  const kyivAdmin = mainAdminDb.collection("chat_rooms").doc("kyiv").collection("messages");

  // Main admin posts with узшник
  await assertSucceeds(
    kyivAdmin.doc("admin_msg").set(
      validChatPayload("obs_admin_001", "kyiv", false, {
        senderName: "узшник",
        senderRole: "MAIN_ADMIN",
      })
    )
  );
  // User posts
  await assertSucceeds(kyivUnauth.doc("user_msg").set(validChatPayload(LOCAL_SENDER_ID, "kyiv")));

  // Operator cannot soft-delete MAIN_ADMIN's message
  await assertFails(
    kyivOp.doc("admin_msg").update({
      isDeleted: true,
      deletedBy: "Оператор",
      text: "[Повідомлення видалено модератором]",
    })
  );

  // Operator CAN soft-delete regular user's message
  await assertSucceeds(
    kyivOp.doc("user_msg").update({
      isDeleted: true,
      deletedBy: "Оператор",
      text: "[Повідомлення видалено модератором]",
    })
  );

  // Operator mutes LOCAL_SENDER_ID for 10 minutes
  await assertSucceeds(
    opDb.collection("chat_moderation").doc(LOCAL_SENDER_ID).set({
      senderId: LOCAL_SENDER_ID,
      senderName: "Спостерігач Київ",
      banned: false,
      mutedUntilMillis: Date.now() + 600_000,
      reason: "Мут (10 хв)",
      moderatorUid: OP_UID,
      moderatorName: "Оператор",
      updatedAtMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    })
  );

  // Sender can read own moderation status, cannot list all
  await assertSucceeds(unauthDb.collection("chat_moderation").doc(LOCAL_SENDER_ID).get());
  await assertFails(unauthDb.collection("chat_moderation").limit(20).get());

  // Muted sender is blocked from posting while muted
  await assertFails(kyivUnauth.doc("blocked_post").set(validChatPayload(LOCAL_SENDER_ID, "kyiv")));

  // Operator lifts mute -> sender can post again
  await assertSucceeds(opDb.collection("chat_moderation").doc(LOCAL_SENDER_ID).delete());
  await assertSucceeds(kyivUnauth.doc("allowed_again").set(validChatPayload(LOCAL_SENDER_ID, "kyiv")));
});

test("Roles: clients cannot create/update/delete /roles; only superadmin/MAIN_ADMIN can list /roles", async () => {
  const mainAdminEmailDb = testEnv.authenticatedContext(MAIN_ADMIN_UID, {
    email: "makstkalenko1108@gmail.com",
    email_verified: true,
  }).firestore();
  const superadminClaimDb = testEnv.authenticatedContext("super_claim_uid", {
    role: "superadmin",
    email: "super@example.com",
    email_verified: true,
  }).firestore();
  const attackerDb = testEnv.authenticatedContext(BOB_UID, {
    email: "attacker@example.com",
    email_verified: true,
  }).firestore();
  const opDb = testEnv.authenticatedContext(OP_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Even owner email or superadmin claim CANNOT create/write /roles from client
  await assertFails(
    mainAdminEmailDb.collection("roles").doc(MAIN_ADMIN_UID).set({
      role: "superadmin",
    })
  );
  await assertFails(
    superadminClaimDb.collection("roles").doc(ALICE_UID).set({
      role: "operator",
    })
  );
  await assertFails(
    attackerDb.collection("roles").doc(BOB_UID).set({
      role: "superadmin",
    })
  );
  await assertFails(
    attackerDb.collection("system_config").doc("moderation").set({
      mainAdminUid: BOB_UID,
      codeHash: "a".repeat(64),
      updatedAt: pastTimestamp(),
    })
  );

  // Seed roles via Admin SDK / Console equivalent (lowercase canonical roles)
  await seedRole(MAIN_ADMIN_UID, "superadmin", true);
  await seedRole(OP_UID, "operator", false);
  await seedRole(ALICE_UID, "ADMIN", false);

  // Still cannot update or delete /roles from client even as superadmin
  await assertFails(
    mainAdminEmailDb.collection("roles").doc(OP_UID).update({ role: "superadmin" })
  );
  await assertFails(
    mainAdminEmailDb.collection("roles").doc(MAIN_ADMIN_UID).delete()
  );
  await assertFails(
    aliceDb.collection("roles").doc(MAIN_ADMIN_UID).delete()
  );
  await assertFails(
    attackerDb.collection("roles").doc(MAIN_ADMIN_UID).delete()
  );

  // Each user can read own role; only superadmin/MAIN_ADMIN can list /roles
  await assertSucceeds(opDb.collection("roles").doc(OP_UID).get());
  await assertFails(opDb.collection("roles").doc(MAIN_ADMIN_UID).get());
  await assertFails(opDb.collection("roles").limit(50).get());
  await assertFails(aliceDb.collection("roles").limit(50).get());
  await assertFails(attackerDb.collection("roles").limit(50).get());
  await assertSucceeds(mainAdminEmailDb.collection("roles").limit(100).get());
  await assertSucceeds(superadminClaimDb.collection("roles").limit(100).get());

  // Only superadmin/MAIN_ADMIN can manage system_config/moderation
  await assertSucceeds(
    mainAdminEmailDb.collection("system_config").doc("moderation").set({
      mainAdminUid: MAIN_ADMIN_UID,
      codeHash: "b".repeat(64),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(opDb.collection("system_config").doc("moderation").get());
  await assertFails(aliceDb.collection("system_config").doc("moderation").get());
});

test("Targets: public read (bounded list); only operator/superadmin can write valid targets", async () => {
  await seedRole(OP_UID, "operator", false);
  await seedRole(MAIN_ADMIN_UID, "superadmin", true);

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const opDb = testEnv.authenticatedContext(OP_UID).firestore();
  const adminDb = testEnv.authenticatedContext(MAIN_ADMIN_UID).firestore();

  const createdAt = pastTimestamp();
  const validTarget = {
    id: "tgt_kyiv_1",
    type: "UAV",
    lat: 50.4501,
    lng: 30.5234,
    source: "operator",
    operatorId: OP_UID,
    operatorName: "Оператор-1",
    locationLabel: "Київ",
    cityId: "kyiv",
    headingDegrees: 180.0,
    altitudeMeters: 300,
    speedKmh: 180,
    quantity: 2,
    notes: "Підтверджено візуально",
    isDowned: false,
    isFalling: false,
    createdAt,
    updatedAt: createdAt,
  };

  // Unauthenticated and regular users CANNOT create targets
  await assertFails(unauthDb.collection("targets").doc("tgt_unauth").set({
    ...validTarget,
    id: "tgt_unauth",
  }));
  await assertFails(aliceDb.collection("targets").doc("tgt_alice").set({
    ...validTarget,
    id: "tgt_alice",
    operatorId: ALICE_UID,
  }));

  // Invalid payloads rejected even for operators
  await assertFails(opDb.collection("targets").doc("tgt_bad_lat").set({
    ...validTarget,
    id: "tgt_bad_lat",
    lat: 12.0, // outside Ukraine bounds
  }));
  await assertFails(opDb.collection("targets").doc("tgt_bad_src").set({
    ...validTarget,
    id: "tgt_bad_src",
    source: "auto",
  }));
  await assertFails(opDb.collection("targets").doc("tgt_bad_op").set({
    ...validTarget,
    id: "tgt_bad_op",
    operatorId: ALICE_UID,
  }));
  await assertFails(opDb.collection("targets").doc("tgt_future").set({
    ...validTarget,
    id: "tgt_future",
    updatedAt: futureTimestamp(),
  }));

  // Operator creates valid target
  await assertSucceeds(opDb.collection("targets").doc("tgt_kyiv_1").set(validTarget));

  // Unauthenticated viewer CAN read & bounded-list (<= 200); unbounded or > 200 fails
  await assertSucceeds(unauthDb.collection("targets").doc("tgt_kyiv_1").get());
  await assertSucceeds(unauthDb.collection("targets").limit(200).get());
  await assertFails(unauthDb.collection("targets").get());
  await assertFails(unauthDb.collection("targets").limit(201).get());

  // Operator updates target (moves lat/lng while keeping id/source/createdAt immutable)
  await assertSucceeds(
    opDb.collection("targets").doc("tgt_kyiv_1").set({
      ...validTarget,
      lat: 50.4712,
      lng: 30.5011,
      updatedAt: pastTimestamp(),
    })
  );
  // Cannot mutate immutable createdAt or source
  await assertFails(
    opDb.collection("targets").doc("tgt_kyiv_1").set({
      ...validTarget,
      createdAt: new Date(Date.now() - 10_000),
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    opDb.collection("targets").doc("tgt_kyiv_1").set({
      ...validTarget,
      source: "manual",
      updatedAt: pastTimestamp(),
    })
  );

  // Regular user & unauthenticated CANNOT update or delete
  await assertFails(aliceDb.collection("targets").doc("tgt_kyiv_1").delete());
  await assertFails(unauthDb.collection("targets").doc("tgt_kyiv_1").delete());

  // Superadmin creates and deletes target; operator deletes own target
  await assertSucceeds(
    adminDb.collection("targets").doc("tgt_admin_1").set({
      ...validTarget,
      id: "tgt_admin_1",
      operatorId: MAIN_ADMIN_UID,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(adminDb.collection("targets").doc("tgt_admin_1").delete());
  await assertSucceeds(opDb.collection("targets").doc("tgt_kyiv_1").delete());
});

test("Operator tracks, audit log, presence, presenceLog, superadmin claim, map reports, visitor presence, and saved places isolation", async () => {
  await seedRole(OP_UID, "operator", false);
  await seedRole(MAIN_ADMIN_UID, "superadmin", true);

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const opDb = testEnv.authenticatedContext(OP_UID).firestore();
  const mainAdminDb = testEnv.authenticatedContext(MAIN_ADMIN_UID, {
    email: "makstkalenko1108@gmail.com",
    email_verified: true,
  }).firestore();
  const superadminClaimDb = testEnv.authenticatedContext("super_claim_uid", {
    role: "superadmin",
    email: "super@example.com",
    email_verified: true,
  }).firestore();

  // Operator writes track & audit log; regular user denied
  await assertSucceeds(
    opDb.collection("operator_tracks").doc("track_1").set({
      id: "mut_1",
      kind: "MANUAL_TARGET",
      targetTrackId: "track_1",
      operatorUid: OP_UID,
      operatorName: "Оператор-1",
      deleted: false,
      version: 1,
      createdAtMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(
    aliceDb.collection("operator_tracks").doc("track_2").set({
      id: "mut_2",
      kind: "MANUAL_TARGET",
      targetTrackId: "track_2",
      operatorUid: ALICE_UID,
      operatorName: "Alice",
      deleted: false,
      version: 1,
      createdAtMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    })
  );

  await assertSucceeds(
    opDb.collection("operator_audit_log").doc("audit_1").set({
      action: "MANUAL_TARGET",
      targetId: "track_1",
      summary: "БпЛА • Київ",
      actorUid: OP_UID,
      actorName: "Оператор-1",
      timestampMillis: Date.now() - 1000,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(opDb.collection("operator_audit_log").orderBy("timestampMillis", "desc").limit(50).get());
  await assertSucceeds(mainAdminDb.collection("operator_audit_log").orderBy("timestampMillis", "desc").limit(50).get());

  // Cloud Presence (/presence/{uid}) & /presenceLog/{entryId}
  const nowMs = Date.now() - 1000;
  await assertSucceeds(
    opDb.collection("presence").doc(OP_UID).set({
      uid: OP_UID,
      online: true,
      name: "Оператор-1",
      role: "OPERATOR",
      activeScreen: "radar",
      connectedAtMillis: nowMs,
      connectedAt: pastTimestamp(),
      lastSeenMillis: nowMs,
      lastSeen: pastTimestamp(),
    })
  );
  // Operator can read own presence, but CANNOT spoof role or list all /presence
  await assertSucceeds(opDb.collection("presence").doc(OP_UID).get());
  await assertFails(opDb.collection("presence").limit(50).get());
  await assertFails(aliceDb.collection("presence").limit(50).get());
  await assertFails(bobDb.collection("presence").doc(OP_UID).get());
  await assertFails(
    aliceDb.collection("presence").doc(ALICE_UID).set({
      uid: ALICE_UID,
      online: true,
      name: "Spoofer",
      role: "MAIN_ADMIN",
      activeScreen: "operator",
      connectedAtMillis: nowMs,
      connectedAt: pastTimestamp(),
      lastSeenMillis: nowMs,
      lastSeen: pastTimestamp(),
    })
  );

  // Presence update (online: false on disconnect) and presenceLog creation
  await assertSucceeds(
    opDb.collection("presence").doc(OP_UID).update({
      online: false,
      lastSeenMillis: Date.now() - 500,
      lastSeen: pastTimestamp(),
    })
  );
  await assertSucceeds(
    opDb.collection("presenceLog").doc("log_op_online").set({
      uid: OP_UID,
      name: "Оператор-1",
      role: "OPERATOR",
      event: "ONLINE",
      screen: "radar",
      timestampMillis: nowMs,
      createdAt: pastTimestamp(),
    })
  );
  await assertFails(opDb.collection("presenceLog").orderBy("timestampMillis", "desc").limit(50).get());
  await assertFails(opDb.collection("presenceLog").doc("log_op_online").delete());

  // Both MAIN_ADMIN role doc and custom claim { role: "superadmin" } CAN list /presence and /presenceLog
  await assertSucceeds(mainAdminDb.collection("presence").limit(100).get());
  await assertSucceeds(mainAdminDb.collection("presenceLog").orderBy("timestampMillis", "desc").limit(100).get());
  await assertSucceeds(superadminClaimDb.collection("presence").limit(100).get());
  await assertSucceeds(superadminClaimDb.collection("presenceLog").orderBy("timestampMillis", "desc").limit(100).get());

  // Map reports: Alice creates PENDING, lists own; Bob cannot read Alice's report; Operator can resolve
  await assertSucceeds(
    aliceDb.collection("map_reports").doc("rep_1").set({
      locationLabel: "Бровари",
      comment: "Неточна точка",
      reportedByUid: ALICE_UID,
      reportedByName: "Alice",
      status: "PENDING",
      createdAtMillis: Date.now() - 1000,
      createdAt: pastTimestamp(),
    })
  );
  await assertSucceeds(aliceDb.collection("map_reports").where("reportedByUid", "==", ALICE_UID).limit(25).get());
  await assertFails(bobDb.collection("map_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("map_reports").orderBy("createdAtMillis", "desc").limit(40).get());
  await assertSucceeds(opDb.collection("map_reports").orderBy("createdAtMillis", "desc").limit(40).get());
  await assertSucceeds(
    opDb.collection("map_reports").doc("rep_1").update({
      status: "RESOLVED",
      resolvedByUid: OP_UID,
      updatedAt: pastTimestamp(),
    })
  );

  // Visitor presence & Users saved places
  await assertSucceeds(
    aliceDb.collection("visitor_presence").doc(ALICE_UID).set({
      uid: ALICE_UID,
      lastSeenMillis: Date.now() - 1000,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("visitor_presence").doc(ALICE_UID).set({
    uid: ALICE_UID,
    lastSeenMillis: Date.now() - 1000,
    updatedAt: pastTimestamp(),
  }));
  await assertSucceeds(aliceDb.collection("visitor_presence").where("lastSeenMillis", ">=", 0).limit(250).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("places").doc("home").set({
      userId: ALICE_UID,
      label: "Дім",
      cityId: "kyiv",
      customRadiusKm: 45,
      updatedAt: pastTimestamp(),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("places").get());
});
