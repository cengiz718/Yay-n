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

test("Unauthenticated users cannot read or write transfers or ai_fixes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/transfers`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").set({
      userId: ALICE_UID,
      title: "backup.zip",
      fileName: "backup.zip",
      transferType: "ZIP_ARCHIVE",
      mimeType: "application/zip",
      sizeBytes: 120,
      contentBase64: "UEsFBgAAAAAAAAAAAAAAAAAAAAAAAA==",
      entryCount: 1,
      shareCode: "GV4821",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/ai_fixes`).get());
});

test("Authenticated owner: valid CloudTransfer create, list, partial update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").set({
      userId: ALICE_UID,
      title: "App Backup",
      fileName: "app-backup.zip",
      transferType: "ZIP_ARCHIVE",
      mimeType: "application/zip",
      sizeBytes: 24,
      contentBase64: "UEsFBgAAAAAAAAAAAAAAAAAAAAAAAA==",
      entryCount: 2,
      shareCode: "GV1029",
      sourceRepo: "cengiz718/demo",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).get()
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").update({
      title: "App Backup v2",
      notes: "Son surum",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable shareCode or createdAt tampering
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").update({
      shareCode: "HACK99",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject ghost fields and @DocumentId `id` key
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_2").set({
      id: "tr_2",
      userId: ALICE_UID,
      title: "Bad",
      fileName: "bad.txt",
      transferType: "SINGLE_FILE",
      mimeType: "text/plain",
      sizeBytes: 4,
      contentBase64: "dGVzdA==",
      entryCount: 1,
      shareCode: "GV9999",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_1").delete()
  );
});

test("Authenticated owner: valid AiFixRecord create, update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/ai_fixes`).doc("fix_1").set({
      userId: ALICE_UID,
      repoFullName: "cengiz718/sample-app",
      branch: "main",
      filePath: "src/Main.kt",
      issueSummary: "NullPointerException riski tespit edildi",
      fixSummary: "Guvenli ?.let kontrolu eklendi",
      severity: "HIGH",
      appliedToGitHub: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/ai_fixes`).doc("fix_1").update({
      appliedToGitHub: true,
      commitSha: "abc123def456",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access must fail
  await assertFails(bobDb.collection(`users/${ALICE_UID}/ai_fixes`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/ai_fixes`).doc("fix_1").get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/transfers`).doc("tr_hijack").set({
      userId: BOB_UID,
      title: "Hijack",
      fileName: "hijack.txt",
      transferType: "SINGLE_FILE",
      mimeType: "text/plain",
      sizeBytes: 4,
      contentBase64: "dGVzdA==",
      entryCount: 1,
      shareCode: "GV0000",
      createdAt: created,
      updatedAt: created,
    })
  );
});
