const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CHARLIE_UID = "charlie_uid_003";
const ADMIN_UID = "admin_karunya_001";
const ADMIN_EMAIL = "karunyathool28@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 2000) {
  return new Date(Date.now() - ms);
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

function validUserProfile(uid, overrides = {}) {
  const ts = nowMinus(5000);
  return {
    userId: uid,
    email: `${uid}@example.com`,
    displayName: "Alice",
    planTier: "FREE",
    creditsRemaining: 25,
    dailyCreditLimit: 25,
    lastCreditResetDate: "2026-12-04",
    preferredSourceLang: "English (US)",
    preferredTargetLang: "Hindi (Standard)",
    autoStopSeconds: 5,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validAppConfig(overrides = {}) {
  const ts = nowMinus(5000);
  return {
    freeDailyCredits: 25,
    liveTranslationEnabled: true,
    multiDeviceRoomsEnabled: true,
    bluetoothAudioEnabled: true,
    cameraScannerEnabled: true,
    aiAssistantEnabled: true,
    responseCachingEnabled: true,
    autoStopDefaultSeconds: 5,
    enabledAiTools: ["grammar_fixer", "text_summarizer"],
    customLanguages: ["Pali|Devanagari Script|South Asian & Ancient"],
    customUpdateFlags: ["pali_script_pack|Pali Buddhist Script|true"],
    announcementBanner: "",
    updatedByEmail: ADMIN_EMAIL,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

// --- 1. UNAUTHENTICATED ACCESS DENIED ---
test("Unauthenticated users are blocked across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("app_config").doc("main").get());
  await assertFails(unauth.collection("rooms").doc("SYN482").get());
  await assertFails(unauth.collection("analytics_daily").get());
});

// --- 2. USER PROFILE, PII ISOLATION & CREDIT INTEGRITY ---
test("User profile: owner creates FREE profile, spends credits, cannot self-grant unlimited or PRO", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  // Regular user cannot create PRO or >25 credits
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validUserProfile(ALICE_UID, { planTier: "PRO", creditsRemaining: 9999 })
    )
  );

  // Regular user creates valid FREE profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID))
  );

  // Cross-user PII read is denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // User spends 1 credit (valid non-increasing update)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      creditsRemaining: 24,
      updatedAt: nowMinus(1000),
    })
  );

  // User cannot increase own credits or self-upgrade planTier
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      creditsRemaining: 999,
      updatedAt: nowMinus(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "PRO",
      updatedAt: nowMinus(500),
    })
  );

  // User can update preferences
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredTargetLang: "Pali (Devanagari)",
      autoStopSeconds: 5,
      updatedAt: nowMinus(500),
    })
  );

  // Daily reset on new date capped at dailyCreditLimit succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      creditsRemaining: 25,
      lastCreditResetDate: "2026-12-05",
      updatedAt: nowMinus(400),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowMinus(300),
    })
  );
});

// --- 3. USER TRANSLATIONS & DAILY STATS SUBCOLLECTIONS ---
test("User translations and daily_stats enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").doc("tr_1").set({
      userId: ALICE_UID,
      sourceText: "Peace to all beings",
      translatedText: "सब्बे सत्ता सुखी होन्तु",
      sourceLang: "English (US)",
      targetLang: "Pali (Devanagari)",
      pronunciation: "Sabbe satta sukhi hontu",
      speakerLabel: "Speaker 1",
      mode: "LIVE_2P",
      fromCache: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("translations").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("translations").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_stats").doc("2026-12-04").set({
      userId: ALICE_UID,
      dateKey: "2026-12-04",
      appName: "LinguaSync",
      viewsCount: 1,
      translationsCount: 1,
      aiToolsCount: 0,
      cacheHitsCount: 0,
      creditsUsed: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_stats").doc("2026-12-04").update({
      viewsCount: 2,
      translationsCount: 2,
      updatedAt: nowMinus(500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("daily_stats").doc("2026-12-04").get()
  );
});

// --- 4. MULTI-DEVICE ROOMS & AUTO-MIRROR LANGUAGE SYNC ---
test("Rooms: host creates, guest joins, members sync languages, outsiders blocked from messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = nowMinus(4000);

  // Alice creates OPEN room
  await assertSucceeds(
    aliceDb.collection("rooms").doc("SYN482").set({
      roomCode: "SYN482",
      hostUid: ALICE_UID,
      hostName: "Alice",
      guestUid: "",
      guestName: "",
      memberUids: [ALICE_UID],
      hostSourceLang: "English (US)",
      hostTargetLang: "Hindi (Standard)",
      autoMirrorEnabled: true,
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob looks up room by exact code and joins
  await assertSucceeds(bobDb.collection("rooms").doc("SYN482").get());
  await assertSucceeds(
    bobDb.collection("rooms").doc("SYN482").update({
      guestUid: BOB_UID,
      guestName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      status: "ACTIVE",
      updatedAt: nowMinus(2000),
    })
  );

  // Bob updates mirrored language preference
  await assertSucceeds(
    bobDb.collection("rooms").doc("SYN482").update({
      hostSourceLang: "Hindi (Standard)",
      hostTargetLang: "English (US)",
      autoMirrorEnabled: true,
      updatedAt: nowMinus(1500),
    })
  );

  // Charlie (non-member) cannot update languages or list rooms unfiltered
  await assertFails(
    charlieDb.collection("rooms").doc("SYN482").update({
      hostSourceLang: "French",
      hostTargetLang: "English (US)",
      updatedAt: nowMinus(1200),
    })
  );
  await assertFails(charlieDb.collection("rooms").get());

  // Filtered member query succeeds for Alice
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Alice posts message in room; Bob reads via memberUids query; Charlie denied
  await assertSucceeds(
    aliceDb.collection("rooms").doc("SYN482").collection("messages").doc("msg_1").set({
      roomCode: "SYN482",
      senderUid: ALICE_UID,
      senderName: "Alice",
      originalText: "Hello Bob",
      translatedText: "नमस्ते बॉब",
      sourceLang: "English (US)",
      targetLang: "Hindi (Standard)",
      pronunciation: "Namaste Bob",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: nowMinus(1000),
      updatedAt: nowMinus(1000),
    })
  );

  await assertSucceeds(
    bobDb
      .collection("rooms")
      .doc("SYN482")
      .collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  // Charlie cannot read Alice's message directly, run unfiltered list, or inject a message
  await assertFails(
    charlieDb.collection("rooms").doc("SYN482").collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("rooms").doc("SYN482").collection("messages").get()
  );
  await assertFails(
    charlieDb.collection("rooms").doc("SYN482").collection("messages").doc("msg_bad").set({
      roomCode: "SYN482",
      senderUid: CHARLIE_UID,
      senderName: "Charlie",
      originalText: "Intrusion",
      translatedText: "Intrusion",
      sourceLang: "English (US)",
      targetLang: "Hindi (Standard)",
      memberUids: [CHARLIE_UID],
      createdAt: nowMinus(900),
      updatedAt: nowMinus(900),
    })
  );

  // Host closes room -> subsequent non-admin language updates are locked (terminal state)
  await assertSucceeds(
    aliceDb.collection("rooms").doc("SYN482").update({
      status: "CLOSED",
      updatedAt: nowMinus(500),
    })
  );
  await assertFails(
    bobDb.collection("rooms").doc("SYN482").update({
      hostSourceLang: "Spanish",
      updatedAt: nowMinus(200),
    })
  );
});

// --- 5. ADMIN CONTROL (STRICTLY VERIFIED karunyathool28@gmail.com ONLY) ---
test("Admin config & analytics_daily strictly require verified karunyathool28@gmail.com", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Spoofed unverified admin email MUST fail (Email Spoofing Test)
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  const regularUserDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  // Non-admin & unverified admin cannot write app_config
  await assertFails(regularUserDb.collection("app_config").doc("main").set(validAppConfig()));
  await assertFails(spoofedAdminDb.collection("app_config").doc("main").set(validAppConfig()));

  // Verified karunyathool28@gmail.com creates & updates app_config
  await assertSucceeds(adminDb.collection("app_config").doc("main").set(validAppConfig()));
  await assertSucceeds(
    adminDb.collection("app_config").doc("main").update({
      freeDailyCredits: 30,
      customUpdateFlags: ["pali_script_pack|Pali Buddhist Script|true", "voice_v2|Voice V2|false"],
      updatedAt: nowMinus(500),
    })
  );

  // Signed-in regular user can read app_config/main (get) to apply toggles, but cannot list or write
  await assertSucceeds(regularUserDb.collection("app_config").doc("main").get());
  await assertFails(regularUserDb.collection("app_config").get());

  // Admin analytics_daily strictly admin-only
  const ts = nowMinus(1000);
  const report = {
    appName: "LinguaSync",
    dateKey: "2026-12-04",
    dailyViews: 142,
    previousDayViews: 0,
    viewsUnavailable: false,
    activeSessions: 48,
    translationsCount: 310,
    aiRequestsCount: 95,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(regularUserDb.collection("analytics_daily").doc("linguasync_2026-12-04").set(report));
  await assertFails(spoofedAdminDb.collection("analytics_daily").doc("linguasync_2026-12-04").set(report));
  await assertSucceeds(adminDb.collection("analytics_daily").doc("linguasync_2026-12-04").set(report));
  await assertSucceeds(adminDb.collection("analytics_daily").get());
  await assertFails(regularUserDb.collection("analytics_daily").get());
});
