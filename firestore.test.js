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

test("Unauthenticated user: cannot read or write chat messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("chat_rooms").doc("general").collection("messages").get()
  );
  await assertFails(
    unauthDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("msg_1")
      .set({
        senderId: ALICE_UID,
        senderName: "Alice",
        roomId: "general",
        text: "Hello",
        createdAt: new Date(Date.now() - 1000),
      })
  );
});

test("Authenticated user: valid Kotlin chat message and target-attached message succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("msg_1")
      .set({
        senderId: ALICE_UID,
        senderName: "Олег (Київ)",
        roomId: "general",
        text: "Бачу рух БпЛА на північ від Броварів",
        createdAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("chat_rooms")
      .doc("kyiv")
      .collection("messages")
      .doc("msg_2")
      .set({
        senderId: ALICE_UID,
        senderName: "Олег (Київ)",
        roomId: "kyiv",
        text: "Поділився ціллю: Крилата ракета біля Борисполя",
        attachedTargetLabel: "Бориспіль",
        attachedThreatType: "CRUISE_MISSILE",
        attachedLat: 50.351,
        attachedLon: 30.9553,
        createdAt: created,
      })
  );

  // List query matching Kotlin ChatRepository.observeMessages(roomId)
  await assertSucceeds(
    aliceDb
      .collection("chat_rooms")
      .doc("kyiv")
      .collection("messages")
      .orderBy("createdAt", "desc")
      .limit(100)
      .get()
  );
});

test("Authenticated user: identity spoofing, invalid room, shadow fields, update, and cross-user delete fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 1000);

  // Spoof senderId
  await assertFails(
    aliceDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("spoof_msg")
      .set({
        senderId: BOB_UID,
        senderName: "Alice",
        roomId: "general",
        text: "Spoof",
        createdAt: created,
      })
  );

  // Invalid roomId
  await assertFails(
    aliceDb
      .collection("chat_rooms")
      .doc("unknown_room")
      .collection("messages")
      .doc("bad_room")
      .set({
        senderId: ALICE_UID,
        senderName: "Alice",
        roomId: "unknown_room",
        text: "Bad room",
        createdAt: created,
      })
  );

  // Shadow extra field / @DocumentId 'id' leak
  await assertFails(
    aliceDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("ghost_msg")
      .set({
        id: "ghost_msg",
        senderId: ALICE_UID,
        senderName: "Alice",
        roomId: "general",
        text: "Shadow",
        createdAt: created,
      })
  );

  // Create legitimate message as Alice, then verify Bob cannot update or delete it, while Alice can delete it
  await assertSucceeds(
    aliceDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("owned_msg")
      .set({
        senderId: ALICE_UID,
        senderName: "Alice",
        roomId: "general",
        text: "Летить у бік Обухова",
        createdAt: created,
      })
  );

  await assertFails(
    bobDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("owned_msg")
      .update({ text: "Tampered" })
  );

  await assertFails(
    bobDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("owned_msg")
      .delete()
  );

  await assertSucceeds(
    aliceDb
      .collection("chat_rooms")
      .doc("general")
      .collection("messages")
      .doc("owned_msg")
      .delete()
  );
});
