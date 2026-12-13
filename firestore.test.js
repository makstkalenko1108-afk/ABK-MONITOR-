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
const LOCAL_SENDER_ID = "obs_9876abcd1234";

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
    senderName: "Спостерігач Київ",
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

test("Chat: unauthenticated user can create, bounded-list, and read messages without login", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const messagesCol = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");

  await assertSucceeds(messagesCol.doc("msg_1").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", false)));
  await assertSucceeds(messagesCol.doc("msg_2").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", true)));
  await assertSucceeds(messagesCol.orderBy("createdAt", "desc").limit(100).get());
  await assertSucceeds(messagesCol.doc("msg_1").get());
});

test("Chat: rejects unbounded list, updates, deletes, invalid senderId, and mismatched roomId", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const kyivCol = unauthDb.collection("chat_rooms").doc("kyiv").collection("messages");

  await assertSucceeds(kyivCol.doc("msg_existing").set(validChatPayload(LOCAL_SENDER_ID, "kyiv", false)));

  // Unbounded list (>100 or missing limit) rejected
  await assertFails(kyivCol.orderBy("createdAt", "desc").get());
  await assertFails(kyivCol.orderBy("createdAt", "desc").limit(101).get());

  // Immutable: updates and deletes rejected
  await assertFails(kyivCol.doc("msg_existing").update({ text: "Edited" }));
  await assertFails(kyivCol.doc("msg_existing").delete());

  // Invalid senderId (too short / invalid chars)
  await assertFails(kyivCol.doc("bad_sender_short").set(validChatPayload("u1", "kyiv")));
  await assertFails(kyivCol.doc("bad_sender_chars").set(validChatPayload("bad sender!", "kyiv")));

  // Mismatched roomId
  await assertFails(kyivCol.doc("bad_room_field").set(validChatPayload(LOCAL_SENDER_ID, "general")));

  // Invalid room name
  await assertFails(
    unauthDb.collection("chat_rooms").doc("unknown").collection("messages").doc("m1").set(
      validChatPayload(LOCAL_SENDER_ID, "unknown")
    )
  );

  // Extra "id" key or future timestamp
  await assertFails(
    kyivCol.doc("ghost").set({
      ...validChatPayload(LOCAL_SENDER_ID, "kyiv"),
      id: "ghost",
    })
  );
  await assertFails(
    kyivCol.doc("future_ts").set({
      ...validChatPayload(LOCAL_SENDER_ID, "kyiv"),
      createdAt: futureTimestamp(),
    })
  );
});

test("Chat: rejects oversized text, invalid attachment coordinates, and unknown threat type", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const col = unauthDb.collection("chat_rooms").doc("general").collection("messages");

  await assertFails(
    col.doc("too_long").set({
      ...validChatPayload(LOCAL_SENDER_ID, "general"),
      text: "a".repeat(601),
    })
  );

  await assertFails(
    col.doc("bad_coords").set({
      ...validChatPayload(LOCAL_SENDER_ID, "general", true),
      attachedLat: 10.0,
    })
  );

  await assertFails(
    col.doc("bad_threat").set({
      ...validChatPayload(LOCAL_SENDER_ID, "general", true),
      attachedThreatType: "ALIEN",
    })
  );
});

test("Users config & subcollections: strictly isolated to authenticated owner and denied to unauthenticated", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());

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
