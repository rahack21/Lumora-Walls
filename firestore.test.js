const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_123";
const BOB_UID = "bob_user_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("daily_wallpapers").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("favorites").doc("fav_1").set({
      userId: ALICE_UID,
      wallpaperId: "fav_1",
      title: "Aurora",
      category: "Nature",
      resolution: "4K",
      sourceType: "BUNDLED",
      sourceRef: "aurora",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, read, and update UserPreferences while cross-user and tampered writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      themeMode: "DARK",
      premiumActive: false,
      premiumPlan: "NONE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      premiumActive: true,
      premiumPlan: "YEARLY",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on create
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      themeMode: "DARK",
      premiumActive: false,
      premiumPlan: "NONE",
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      themeMode: "DARK",
      premiumActive: false,
      premiumPlan: "NONE",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));
});

test("Owner can manage favorites and list empty/populated subcollection; cross-user blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Empty list query succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_4k").set({
      userId: ALICE_UID,
      wallpaperId: "aurora_4k",
      title: "Midnight Aurora",
      category: "Nature",
      resolution: "4K",
      sourceType: "BUNDLED",
      sourceRef: "aurora",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject extra `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("bad_fav").set({
      id: "bad_fav",
      userId: ALICE_UID,
      wallpaperId: "bad_fav",
      title: "Bad",
      category: "Nature",
      resolution: "4K",
      sourceType: "BUNDLED",
      sourceRef: "aurora",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_4k").delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("aurora_4k").delete());
});

test("Owner can create and list daily AI-generated wallpaper metadata with strict validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_wallpapers").doc("gen_amoled_1").set({
      userId: ALICE_UID,
      title: "Obsidian Ripple",
      category: "AMOLED",
      prompt: "Dark smoked glass wave on pure black background",
      resolution: "4K",
      dateKey: "2026-12-31",
      localFileName: "gen_amoled_1.jpg",
      tags: ["amoled", "dark", "4k"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // List matches repository query
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_wallpapers").get()
  );

  // Reject invalid dateKey format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_wallpapers").doc("gen_bad_date").set({
      userId: ALICE_UID,
      title: "Bad Date",
      category: "AMOLED",
      prompt: "Dark wave",
      resolution: "4K",
      dateKey: "31-12-2026",
      localFileName: "gen_bad.jpg",
      tags: ["amoled"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user list blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("daily_wallpapers").get());
});
