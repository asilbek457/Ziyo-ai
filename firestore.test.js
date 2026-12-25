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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("chatSessions").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .doc("sess_1")
      .set({
        userId: ALICE_UID,
        title: "Unauthorized",
        modeKey: "universal",
        lastMessagePreview: "hi",
        createdAt: now,
        updatedAt: now,
      })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("toolResults").get()
  );
});

test("Owner can create, list, update summary/mode, and delete chat sessions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);
  const sessRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatSessions")
    .doc("sess_1");

  await assertSucceeds(
    sessRef.set({
      userId: ALICE_UID,
      title: "Salom Ziyo AI",
      modeKey: "universal",
      lastMessagePreview: "Assalomu alaykum",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Matches Kotlin query: orderBy("updatedAt", DESCENDING)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Partial update allowed fields only
  await assertSucceeds(
    sessRef.update({
      modeKey: "teacher",
      lastMessagePreview: "Yaxshi savol!",
      updatedAt: updated,
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    sessRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Shadow/extra field rejected on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .doc("sess_2")
      .set({
        id: "sess_2",
        userId: ALICE_UID,
        title: "Bad extra id",
        modeKey: "universal",
        lastMessagePreview: "",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Invalid modeKey rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .doc("sess_3")
      .set({
        userId: ALICE_UID,
        title: "Invalid mode",
        modeKey: "admin_mode",
        lastMessagePreview: "",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chatSessions")
      .doc("sess_4")
      .set({
        userId: ALICE_UID,
        title: "Future ts",
        modeKey: "universal",
        lastMessagePreview: "",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  await assertSucceeds(sessRef.delete());
});

test("Cross-user access is strictly blocked", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("chatSessions")
      .doc("bob_sess")
      .set({
        userId: BOB_UID,
        title: "Bob Private",
        modeKey: "coder",
        lastMessagePreview: "secret",
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("chatSessions")
      .doc("bob_sess")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("chatSessions")
      .doc("bob_sess")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("chatSessions")
      .doc("bob_sess")
      .delete()
  );
});

test("Chat messages enforce schema, optional localImageUri, and disallow updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const msgsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("chatSessions")
    .doc("sess_1")
    .collection("messages");

  // User message with optional localImageUri
  await assertSucceeds(
    msgsCol.doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Bu rasmni tahlil qil",
      hasError: false,
      localImageUri: "file:///data/user/0/app/files/chat_images/img_1.jpg",
      createdAt: now,
    })
  );

  // Model message without optional localImageUri
  await assertSucceeds(
    msgsCol.doc("msg_2").set({
      userId: ALICE_UID,
      role: "model",
      text: "Albatta, bu rasmda...",
      hasError: false,
      createdAt: now,
    })
  );

  // Matches Kotlin query: orderBy("createdAt", ASCENDING)
  await assertSucceeds(msgsCol.orderBy("createdAt", "asc").get());

  // Updating message disallowed
  await assertFails(msgsCol.doc("msg_2").update({ text: "Tampered" }));

  // Null localImageUri rejected (Kotlin strips nulls)
  await assertFails(
    msgsCol.doc("msg_3").set({
      userId: ALICE_UID,
      role: "user",
      text: "Bad null",
      hasError: false,
      localImageUri: null,
      createdAt: now,
    })
  );

  // Delete allowed for owner (used by retry)
  await assertSucceeds(msgsCol.doc("msg_2").delete());
});

test("Tool results allow owner create, filtered query, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const col = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("toolResults");

  await assertSucceeds(
    col.doc("res_1").set({
      userId: ALICE_UID,
      toolKey: "summarize",
      inputPreview: "Uzun maqola...",
      outputText: "Asosiy xulosa...",
      createdAt: now,
    })
  );

  // Matches Kotlin query: whereEqualTo("toolKey", key).orderBy("createdAt", DESCENDING).limit(10)
  await assertSucceeds(
    col.where("toolKey", "==", "summarize").orderBy("createdAt", "desc").limit(10).get()
  );

  // Invalid toolKey rejected
  await assertFails(
    col.doc("res_2").set({
      userId: ALICE_UID,
      toolKey: "unknown_tool",
      inputPreview: "Test",
      outputText: "Test",
      createdAt: now,
    })
  );

  await assertSucceeds(col.doc("res_1").delete());
});
