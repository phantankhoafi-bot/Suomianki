const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_suomi_123";
const BOB_UID = "bob_suomi_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    displayName: "Minh Suomi",
    email: "minh@example.com",
    photoUrl: "https://example.com/avatar.png",
    dailyNewLimit: 20,
    dailyReviewLimit: 100,
    dailyGoalReviews: 30,
    themePreference: "system",
    ttsSpeechRate: 0.95,
    geminiModel: "gemini-3.5-flash-lite",
    clientUpdatedAt: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validDeck(uid, ts = new Date(Date.now() - 2000)) {
  const nowMs = Date.now() - 2000;
  return {
    userId: uid,
    name: "Suomi A1",
    description: "Từ vựng cơ bản",
    newLimitPerDay: 20,
    reviewLimitPerDay: 100,
    clientCreatedAt: nowMs,
    clientUpdatedAt: nowMs,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validCard(uid, deckCloudId = "deck_a1_001", ts = new Date(Date.now() - 2000)) {
  const nowMs = Date.now() - 2000;
  return {
    userId: uid,
    deckCloudId,
    deckName: "Suomi A1",
    lemma: "kauppa",
    inputForm: "kaupassa",
    inputFormExplanation: "Inessiivi số ít của kauppa",
    meanings: ["cửa hàng", "tiệm tạp hóa"],
    partOfSpeech: "noun",
    cefrLevel: "A1",
    sourceSentence: "Käyn kaupassa.",
    tags: ["mua sắm", "A1"],
    linguistics: {
      nounAdj: {
        wordType: "Kotus 10",
        kptGradation: "pp → p",
        sgGenetiivi: "kaupan",
        sgPartitiivi: "kauppaa",
        sgInessiivi: "kaupassa",
        sgIllatiivi: "kauppaan",
      },
      examples: [
        { finnish: "Käyn kaupassa.", vietnamese: "Tôi đi cửa hàng.", level: "A1" },
      ],
      memoryTip: "Nhớ kauppa = cửa hàng",
    },
    needsCheck: false,
    state: 0,
    dueAt: nowMs,
    stability: 0.0,
    difficulty: 0.0,
    elapsedDays: 0,
    scheduledDays: 0,
    reps: 0,
    lapses: 0,
    suspended: false,
    buriedUntil: 0,
    clientCreatedAt: nowMs,
    clientUpdatedAt: nowMs,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validReviewLog(uid, deckCloudId = "deck_a1_001", cardCloudId = "card_kauppa_001", ts = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    deckCloudId,
    deckName: "Suomi A1",
    cardCloudId,
    cardLemma: "kauppa",
    rating: 3,
    studyMode: "FI_TO_VI",
    stateBefore: 0,
    stateAfter: 2,
    stabilityBefore: 0.0,
    stabilityAfter: 3.173,
    difficultyBefore: 0.0,
    difficultyAfter: 4.93,
    elapsedDays: 0,
    scheduledDays: 3,
    durationMs: 2400,
    reviewedAt: Date.now() - 2000,
    createdAt: ts,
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

test("Unauthenticated users cannot read or write profiles, decks, cards, or reviewLogs", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("decks").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("decks").doc("deck_1").set(validDeck(ALICE_UID)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("cards").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("reviewLogs").get());
});

test("User profile: owner CRUD succeeds, listing users and cross-user PII reads fail", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      dailyGoalReviews: 45,
      themePreference: "dark",
      clientUpdatedAt: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing /users is always forbidden (PII isolation)
  await assertFails(alice.collection("users").get());
  // Cross-user read & write denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ dailyGoalReviews: 99 }));

  // Immutable createdAt mutation rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field / shadow update rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Decks subcollection: owner create/update/list/delete succeed; cross-user & invalid payloads fail", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("decks").doc("deck_a1_001").set(validDeck(ALICE_UID, created))
  );
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("decks").get());
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("decks").doc("deck_a1_001").update({
      name: "Suomi A1-A2",
      description: "Cập nhật mô tả",
      clientUpdatedAt: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user access denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("decks").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("decks").doc("deck_a1_001").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("decks").doc("deck_a1_001").delete());

  // Extra @DocumentId "id" key rejected on create
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("decks").doc("deck_bad_id_field").set({
      ...validDeck(ALICE_UID, created),
      id: "deck_bad_id_field",
    })
  );

  // Future timestamp rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("decks").doc("deck_future").set(
      validDeck(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Invalid doc ID rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("decks").doc("bad id!@#").set(validDeck(ALICE_UID, created))
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("decks").doc("deck_a1_001").delete());
});

test("Cards subcollection: Kotlin create, content update, FSRS update, list, delete succeed; tampering fails", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const cardRef = alice.collection("users").doc(ALICE_UID).collection("cards").doc("card_kauppa_001");

  await assertSucceeds(cardRef.set(validCard(ALICE_UID, "deck_a1_001", created)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("cards").get());

  // FSRS review update (Action 2)
  await assertSucceeds(
    cardRef.update({
      state: 2,
      dueAt: Date.now() + 86400000,
      stability: 3.173,
      difficulty: 4.93,
      elapsedDays: 0,
      scheduledDays: 3,
      reps: 1,
      lapses: 0,
      lastReviewAt: Date.now() - 1000,
      clientUpdatedAt: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid CEFR level rejected
  await assertFails(
    cardRef.update({
      cefrLevel: "Z9",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected
  await assertFails(
    cardRef.update({
      hackedFlag: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("cards").doc("card_kauppa_001").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("cards").get());

  await assertSucceeds(cardRef.delete());
});

test("ReviewLogs subcollection: append-only create/list/delete succeed; update and cross-user fail", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const logRef = alice.collection("users").doc(ALICE_UID).collection("reviewLogs").doc("log_001");

  await assertSucceeds(logRef.set(validReviewLog(ALICE_UID)));
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("reviewLogs").get());

  // Immutable review log update forbidden
  await assertFails(logRef.update({ rating: 4 }));

  // Invalid rating bounds rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("reviewLogs").doc("log_bad").set({
      ...validReviewLog(ALICE_UID),
      rating: 9,
    })
  );

  // Cross-user denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("reviewLogs").get());

  await assertSucceeds(logRef.delete());
});
