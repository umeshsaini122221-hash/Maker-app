const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";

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

test("Unauthenticated user cannot read or write projects, scenes, history, or settings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").set({
      userId: ALICE_UID,
      title: "AI Space Facts",
      topic: "Space exploration",
      language: "HI",
      aspectRatio: "LANDSCAPE_16_9",
      targetDurationSec: 60,
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("history").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences").get());
});

test("Authenticated owner can create, update, query, and delete projects and scenes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");

  await assertSucceeds(
    projRef.set({
      userId: ALICE_UID,
      title: "Chandrayaan Mission",
      topic: "India Moon Mission Hindi Explainer",
      language: "HI",
      aspectRatio: "LANDSCAPE_16_9",
      targetDurationSec: 60,
      status: "DRAFT",
      subtitlesEnabled: true,
      subtitleStyle: "BOLD_NEON",
      transitionStyle: "FADE",
      musicPreset: "CINEMATIC_PULSE",
      voiceSpeed: 1.0,
      voiceVolume: 0.9,
      musicVolume: 0.2,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin observeProjects
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Scene create with parent existence verified
  const sceneRef = projRef.collection("scenes").doc("scene_1");
  await assertSucceeds(
    sceneRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      orderIndex: 0,
      title: "Intro Hook",
      narrationText: "Namaskar dosto, aaj hum baat karenge Chandrayaan ki.",
      visualPrompt: "Rocket launching at night with glowing neon sky blue trail",
      mediaType: "VIDEO_CLIP",
      aiReason: "High-motion launch sequence benefits from moving video clip",
      durationSec: 8,
      assetStatus: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update on project
  await assertSucceeds(
    projRef.update({
      status: "PLANNED",
      youtubeTitle: "Chandrayaan Explained in 60s",
      youtubeTags: ["chandrayaan", "isro", "hindi"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update on scene
  await assertSucceeds(
    sceneRef.update({
      mediaType: "IMAGE",
      assetStatus: "READY",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field ("shadow update") and @DocumentId "id" field
  await assertFails(
    projRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_2").set({
      id: "proj_2",
      userId: ALICE_UID,
      title: "Bad Doc",
      topic: "Test",
      language: "EN",
      aspectRatio: "SHORTS_9_16",
      targetDurationSec: 30,
      status: "DRAFT",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user access is strictly denied across projects, scenes, history, and settings", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").set({
      userId: BOB_UID,
      title: "Bob Secret Video",
      topic: "Bob topic",
      language: "EN",
      aspectRatio: "SHORTS_9_16",
      targetDurationSec: 30,
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").doc("bob_proj").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("spoof_proj").set({
      userId: BOB_UID,
      title: "Spoofed",
      topic: "Spoof",
      language: "EN",
      aspectRatio: "LANDSCAPE_16_9",
      targetDurationSec: 45,
      status: "DRAFT",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("History records are create-only immutable snapshots and settings validate cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const histRef = aliceDb.collection("users").doc(ALICE_UID).collection("history").doc("exp_1");
  await assertSucceeds(
    histRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      title: "Chandrayaan Video",
      language: "HI",
      aspectRatio: "LANDSCAPE_16_9",
      durationSec: 58,
      fileSizeBytes: 2450000,
      localFilePath: "/data/user/0/app/files/export_1.mp4",
      renderMode: "ON_DEVICE_MP4",
      sceneCount: 5,
      createdAt: now,
    })
  );

  // History updates must fail (immutable)
  await assertFails(
    histRef.update({
      title: "Tampered",
    })
  );

  // Settings doc
  const settingsRef = aliceDb.collection("users").doc(ALICE_UID).collection("settings").doc("preferences");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      defaultLanguage: "HI",
      defaultAspectRatio: "LANDSCAPE_16_9",
      defaultDurationSec: 60,
      preferredVoiceMode: "ON_DEVICE_TTS",
      preferredVideoMode: "HYBRID_MOTION_ENGINE",
      createdAt: now,
      updatedAt: now,
    })
  );
});
