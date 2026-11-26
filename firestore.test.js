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

function buildValidProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Aarav Sharma",
    email: "aarav@example.com",
    planTier: "FREE",
    preferredLanguage: "AUTO",
    preferredTone: "BALANCED",
    themeMode: "NEBULA_DARK",
    dailyMessagesUsed: 0,
    dailyImagesUsed: 0,
    usageDateKey: "2026-11-26",
    createdAt: ts,
    updatedAt: ts,
  };
}

function buildValidConversation(uid, ts) {
  return {
    userId: uid,
    title: "Hindi & English Chat",
    lastMessagePreview: "Namaste! How can I help?",
    languageMode: "AUTO",
    messageCount: 2,
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildValidProfile(ALICE_UID, ts))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("generatedImages").get()
  );
});

test("UserProfile: owner can create, read, and partially update settings & plan", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create without optional photoUrl
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildValidProfile(ALICE_UID, created))
  );

  // Read own profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update: upgrade plan to PREMIUM & change language to HINDI
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "PREMIUM",
      preferredLanguage: "HINDI",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "FREE",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "ENTERPRISE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("UserProfile: cross-user access and UID spoofing are denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set(buildValidProfile(BOB_UID, ts))
  );

  // Alice cannot read or update Bob's profile
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      planTier: "PREMIUM",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot create a profile with Bob's userId inside her doc
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(buildValidProfile(BOB_UID, ts))
  );
});

test("Conversations & Messages: atomic batch create, ordered list query, update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 10000);

  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  const msgRef = convRef.collection("messages").doc("msg_1");

  // Atomic batch write creating conversation + first message (mirrors Kotlin repository)
  const batch = aliceDb.batch();
  batch.set(convRef, buildValidConversation(ALICE_UID, ts));
  batch.set(msgRef, {
    userId: ALICE_UID,
    conversationId: "conv_1",
    role: "USER",
    text: "मुझे एक कविता लिख कर दो",
    languageTag: "HINDI",
    hasAttachment: false,
    createdAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Mirror Kotlin list queries
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").orderBy("updatedAt", "desc").get()
  );
  await assertSucceeds(
    convRef.collection("messages").orderBy("createdAt", "asc").get()
  );

  // Partial conversation update (rename title / increment preview)
  await assertSucceeds(
    convRef.update({
      title: "Hindi Poetry Session",
      lastMessagePreview: "यहाँ एक सुंदर कविता है...",
      messageCount: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject inserting @DocumentId `id` field into message payload
  await assertFails(
    convRef.collection("messages").doc("msg_2").set({
      id: "msg_2",
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "MODEL",
      text: "Invalid id field",
      languageTag: "ENGLISH",
      hasAttachment: false,
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Reject message update (messages are immutable)
  await assertFails(
    msgRef.update({ text: "Tampered" })
  );

  // Reject message under non-existent conversation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations")
      .doc("missing_conv").collection("messages").doc("msg_orphan").set({
        userId: ALICE_UID,
        conversationId: "missing_conv",
        role: "USER",
        text: "Orphan message",
        languageTag: "ENGLISH",
        hasAttachment: false,
        createdAt: new Date(Date.now() - 500),
      })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1")
      .collection("messages").get()
  );
});

test("GeneratedImages: owner can create, list, and delete; cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  const imgRef = aliceDb.collection("users").doc(ALICE_UID).collection("generatedImages").doc("img_1");

  await assertSucceeds(
    imgRef.set({
      userId: ALICE_UID,
      prompt: "Cyberpunk lotus glowing in dark purple neon rain",
      aspectRatio: "SQUARE_1_1",
      modelName: "gemini-nano-banana-2.1",
      localFileName: "img_1.png",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generatedImages").orderBy("createdAt", "desc").get()
  );

  // Reject empty prompt or invalid aspectRatio
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generatedImages").doc("img_bad").set({
      userId: ALICE_UID,
      prompt: "",
      aspectRatio: "SQUARE_1_1",
      modelName: "gemini-nano-banana-2.1",
      localFileName: "img_bad.png",
      createdAt: ts,
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("generatedImages").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("generatedImages").doc("img_1").delete()
  );

  // Owner delete succeeds
  await assertSucceeds(imgRef.delete());
});
