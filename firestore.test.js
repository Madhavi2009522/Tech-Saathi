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

test("Unauthenticated user cannot read or write any Tech Saathi collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("c1")
      .set({
        userId: ALICE_UID,
        name: "Daughter",
        relationship: "Daughter",
        phoneNumber: "+91 9876543210",
        category: "FAMILY",
        createdAt: ts,
        updatedAt: ts,
      })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("messages").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scam_checks").get()
  );
});

test("Owner can create and partially update preferences; shadow keys & immutable changes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      preferredLanguage: "en",
      saveChatHistory: false,
      largeTextEnabled: true,
      speechSlowMode: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update matching Kotlin repository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "te",
      saveChatHistory: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid language code rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "fr",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      speechSlowMode: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can CRUD trusted contacts; cross-user access & @DocumentId key rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_1")
      .set({
        userId: ALICE_UID,
        name: "Ananya Rao",
        relationship: "Daughter",
        phoneNumber: "+91 98765 43210",
        category: "FAMILY",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Empty or matching list query succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );

  // Partial update succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_1")
      .update({
        name: "Ananya",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject storing `id` field when Kotlin uses @DocumentId
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_2")
      .set({
        id: "contact_2",
        userId: ALICE_UID,
        name: "Doctor",
        relationship: "Doctor",
        phoneNumber: "9123456789",
        category: "DOCTOR",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Cross-user read/write/delete rejected
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_1")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("contacts").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("contacts")
      .doc("contact_1")
      .delete()
  );
});

test("Messages and Scam Checks enforce schema, immutability, and user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        role: "user",
        text: "How can I send a photo to my daughter?",
        language: "en",
        createdAt: ts,
      })
  );

  // Updates to messages disallowed
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("messages")
      .doc("msg_1")
      .update({ text: "Tampered" })
  );

  // Valid scam check create
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scam_checks")
      .doc("check_1")
      .set({
        userId: ALICE_UID,
        inputType: "MESSAGE",
        summary: "Prize claim SMS asking to click link",
        riskLevel: "HIGH",
        indicators: ["Unexpected prize claim", "Suspicious link"],
        explanation: "Unexpected prize claims often lead to phishing sites.",
        safetySteps: ["Do not tap the link", "Delete the message"],
        language: "en",
        createdAt: ts,
      })
  );

  // Cross-user access denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("scam_checks").get()
  );

  // Invalid riskLevel denied
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("scam_checks")
      .doc("check_2")
      .set({
        userId: ALICE_UID,
        inputType: "CALL",
        summary: "Bank call",
        riskLevel: "EXTREME",
        indicators: [],
        explanation: "Test",
        safetySteps: [],
        language: "hi",
        createdAt: ts,
      })
  );
});
