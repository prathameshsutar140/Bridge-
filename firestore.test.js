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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("translations").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_unauth")
      .set({
        userId: ALICE_UID,
        sourceText: "Hello",
        translatedText: "Hola",
        sourceLanguage: "en",
        targetLanguage: "es",
        translationEngine: "Offline ML Kit",
        favorite: false,
        clientCreatedAt: Date.now() - 2000,
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});

test("UserSyncProfile enforces owner-only get, rejects list, validates schema and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      sourceLanguage: "en",
      targetLanguage: "es",
      themeMode: 1,
      fontScale: 1.0,
      autoSyncEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner get succeeds; root list fails; cross-user get/write fails
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      sourceLanguage: "fr",
      targetLanguage: "ja",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field injection fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 300),
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("TranslationHistory subcollection: owner create, partial favorite update, list query, cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const clientCreatedAt = Date.now() - 5000;

  // Empty subcollection list query succeeds (allow list does not read existing())
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .orderBy("clientCreatedAt", "desc")
      .get()
  );

  // Valid create (no @DocumentId 'id' key)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_abc123")
      .set({
        userId: ALICE_UID,
        sourceText: "Good morning",
        translatedText: "Buenos días",
        sourceLanguage: "en",
        targetLanguage: "es",
        translationEngine: "Offline ML Kit",
        favorite: false,
        clientCreatedAt,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Action A: partial favorite update succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_abc123")
      .update({
        favorite: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject future timestamp (> request.time)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_future")
      .set({
        userId: ALICE_UID,
        sourceText: "Future",
        translatedText: "Futuro",
        sourceLanguage: "en",
        targetLanguage: "es",
        translationEngine: "Offline ML Kit",
        favorite: false,
        clientCreatedAt,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  // Reject ghost 'id' field in create payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_ghost_id")
      .set({
        id: "tr_ghost_id",
        userId: ALICE_UID,
        sourceText: "Hello",
        translatedText: "Hola",
        sourceLanguage: "en",
        targetLanguage: "es",
        translationEngine: "Offline ML Kit",
        favorite: false,
        clientCreatedAt,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject identity spoofing
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_spoof")
      .set({
        userId: BOB_UID,
        sourceText: "Spoof",
        translatedText: "Spoof",
        sourceLanguage: "en",
        targetLanguage: "es",
        translationEngine: "Offline ML Kit",
        favorite: false,
        clientCreatedAt,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("translations").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("translations")
      .doc("tr_abc123")
      .delete()
  );
});

test("Conversation sessions and messages enforce parent gate, role bounds, and ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const clientTs = Date.now() - 5000;

  // Orphaned message without parent conversation must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_missing")
      .collection("messages")
      .doc("msg_orphan")
      .set({
        userId: ALICE_UID,
        conversationId: "conv_missing",
        speakerRole: 1,
        sourceLanguage: "en",
        targetLanguage: "hi",
        originalText: "Hi",
        translatedText: "नमस्ते",
        engineUsed: "Offline ML Kit",
        clientCreatedAt: clientTs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Create parent conversation session
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .set({
        userId: ALICE_UID,
        speakerALang: "en",
        speakerBLang: "hi",
        title: "English ↔ Hindi",
        clientCreatedAt: clientTs,
        clientUpdatedAt: clientTs,
        messageCount: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Valid child message succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        speakerRole: 1,
        sourceLanguage: "en",
        targetLanguage: "hi",
        originalText: "Where is the station?",
        translatedText: "स्टेशन कहाँ है?",
        engineUsed: "Offline ML Kit",
        clientCreatedAt: clientTs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Invalid speakerRole (3) must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .doc("msg_bad_role")
      .set({
        userId: ALICE_UID,
        conversationId: "conv_1",
        speakerRole: 3,
        sourceLanguage: "en",
        targetLanguage: "hi",
        originalText: "Test",
        translatedText: "परीक्षण",
        engineUsed: "Offline ML Kit",
        clientCreatedAt: clientTs,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user access denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("conversations")
      .doc("conv_1")
      .collection("messages")
      .get()
  );
});
