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

function validChatPayload(senderId, roomId = "general", withAttachment = false) {
  const payload = {
    senderId,
    senderName: "Спостерігач ABK",
    roomId,
    text: "Шахед курсом на Київ",
    createdAt: pastTimestamp(),
  };
  if (withAttachment) {
    payload.attachedTargetLabel = "Бровари";
    payload.attachedThreatType = "UAV";
    payload.attachedLat = 50.51;
    payload.attachedLon = 30.79;
  }
  return payload;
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

test("Chat: unauthenticated user cannot list, get, create, or delete messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const messagesCol = unauthDb.collection("chat_rooms").doc("general").collection("messages");

  await assertFails(messagesCol.orderBy("createdAt", "desc").limit(100).get());
  await assertFails(messagesCol.doc("msg_1").get());
  await assertFails(messagesCol.doc("msg_1").set(validChatPayload(ALICE_UID)));
  await assertFails(messagesCol.doc("msg_1").delete());
});

test("Chat: authenticated user can create, query, read, and delete own message", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const messagesCol = aliceDb.collection("chat_rooms").doc("kyiv").collection("messages");

  await assertSucceeds(messagesCol.doc("msg_1").set(validChatPayload(ALICE_UID, "kyiv", false)));
  await assertSucceeds(messagesCol.doc("msg_2").set(validChatPayload(ALICE_UID, "kyiv", true)));
  await assertSucceeds(messagesCol.orderBy("createdAt", "desc").limit(100).get());
  await assertSucceeds(messagesCol.doc("msg_1").get());
  await assertSucceeds(messagesCol.doc("msg_1").delete());
});

test("Chat: rejects spoofed senderId, mismatched roomId, invalid room, and extra/id keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const kyivCol = aliceDb.collection("chat_rooms").doc("kyiv").collection("messages");

  // Spoofed senderId
  await assertFails(kyivCol.doc("bad_sender").set(validChatPayload(BOB_UID, "kyiv")));
  // Mismatched roomId
  await assertFails(kyivCol.doc("bad_room_field").set(validChatPayload(ALICE_UID, "general")));
  // Invalid room name
  await assertFails(
    aliceDb.collection("chat_rooms").doc("unknown").collection("messages").doc("m1").set(
      validChatPayload(ALICE_UID, "unknown")
    )
  );
  // Extra ghost field or redundant "id" field
  await assertFails(
    kyivCol.doc("ghost").set({
      ...validChatPayload(ALICE_UID, "kyiv"),
      id: "ghost",
    })
  );
  await assertFails(
    kyivCol.doc("future_ts").set({
      ...validChatPayload(ALICE_UID, "kyiv"),
      createdAt: futureTimestamp(),
    })
  );
});

test("Chat: rejects invalid attachment bounds, oversized text, and cross-user delete or update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const colAlice = aliceDb.collection("chat_rooms").doc("general").collection("messages");
  const colBob = bobDb.collection("chat_rooms").doc("general").collection("messages");

  await assertSucceeds(colAlice.doc("msg_owned").set(validChatPayload(ALICE_UID, "general", true)));

  // Cross-user delete forbidden
  await assertFails(colBob.doc("msg_owned").delete());
  // Update forbidden even by author
  await assertFails(colAlice.doc("msg_owned").update({ text: "Edited" }));

  // Oversized text (>600)
  await assertFails(
    colAlice.doc("too_long").set({
      ...validChatPayload(ALICE_UID, "general"),
      text: "a".repeat(601),
    })
  );

  // Out-of-bounds attachment coordinates
  await assertFails(
    colAlice.doc("bad_coords").set({
      ...validChatPayload(ALICE_UID, "general", true),
      attachedLat: 10.0,
    })
  );

  // Invalid threat enum
  await assertFails(
    colAlice.doc("bad_threat").set({
      ...validChatPayload(ALICE_UID, "general", true),
      attachedThreatType: "ALIEN",
    })
  );
});

test("Users config & subcollections: strictly isolated to authenticated owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceDoc = aliceDb.collection("users").doc(ALICE_UID);
  const ts = pastTimestamp();
  await assertSucceeds(
    aliceDoc.set({
      userId: ALICE_UID,
      radarTitle: "ABK_MONITOR",
      refreshIntervalSeconds: 45,
      targetRetentionMinutes: 25,
      vibrateOnWatchlistThreat: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  await assertSucceeds(
    aliceDoc.collection("watchlist").doc("kyiv_city").set({
      userId: ALICE_UID,
      kind: "city",
      refId: "kyiv",
      displayName: "Київ",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get());
});
