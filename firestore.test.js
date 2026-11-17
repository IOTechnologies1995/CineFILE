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
  return new Date(Date.now() - 2000);
}

function validMoviePayload(uid, overrides = {}) {
  return {
    userId: uid,
    barcode: "012569828346",
    title: "Blade Runner 2049",
    releaseYear: 2017,
    director: "Denis Villeneuve",
    runtimeMinutes: 164,
    mpaRating: "R",
    genres: ["Sci-Fi", "Neo-Noir"],
    synopsis: "A young blade runner discovers a long-buried secret.",
    cast: ["Ryan Gosling", "Harrison Ford"],
    physicalFormat: "4K UHD",
    editionNotes: "Collector's Steelbook",
    streamingPlatforms: ["Max", "Prime Video"],
    userRating: 4.5,
    watched: true,
    watchCount: 2,
    personalNotes: "Reference Dolby Vision disc.",
    createdAt: pastTimestamp(),
    updatedAt: pastTimestamp(),
    ...overrides,
  };
}

function validWatchLogPayload(uid, overrides = {}) {
  return {
    userId: uid,
    movieId: "movie_1",
    title: "Blade Runner 2049",
    releaseYear: 2017,
    director: "Denis Villeneuve",
    genres: ["Sci-Fi", "Neo-Noir"],
    userRating: 5.0,
    source: "Physical Disc",
    notes: "Watched in 4K HDR.",
    watchedAt: pastTimestamp(),
    createdAt: pastTimestamp(),
    ...overrides,
  };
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

test("Unauthenticated user cannot read or list movies", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/movies`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/movies`).doc("movie_1").get()
  );
});

test("Owner can create, read, list, update, and delete valid movie", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection(`users/${ALICE_UID}/movies`).doc("movie_1");

  await assertSucceeds(docRef.set(validMoviePayload(ALICE_UID)));
  await assertSucceeds(docRef.get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/movies`).get());
  await assertSucceeds(
    docRef.update({
      userRating: 5.0,
      updatedAt: pastTimestamp(),
    })
  );
  await assertSucceeds(docRef.delete());
});

test("Cross-user access to movies is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection(`users/${ALICE_UID}/movies`)
      .doc("movie_1")
      .set(validMoviePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/movies`).doc("movie_1").get()
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/movies`).get());
  await assertFails(
    bobDb
      .collection(`users/${ALICE_UID}/movies`)
      .doc("movie_1")
      .update({ userRating: 1.0, updatedAt: pastTimestamp() })
  );
});

test("Shadow update with ghost field or invalid rating fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb.collection(`users/${ALICE_UID}/movies`).doc("movie_1");

  await assertFails(
    docRef.set(validMoviePayload(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    docRef.set(validMoviePayload(ALICE_UID, { userRating: 6.5 }))
  );
  await assertFails(
    docRef.set(validMoviePayload(ALICE_UID, { physicalFormat: "LaserDisc" }))
  );
});

test("Owner can create, list, update, and delete watchLogs; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const logRef = aliceDb.collection(`users/${ALICE_UID}/watchLogs`).doc("log_1");

  await assertSucceeds(logRef.set(validWatchLogPayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/watchLogs`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/watchLogs`).get());
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/watchLogs`).doc("log_1").get()
  );
  await assertSucceeds(logRef.update({ userRating: 4.0 }));
  await assertSucceeds(logRef.delete());
});
