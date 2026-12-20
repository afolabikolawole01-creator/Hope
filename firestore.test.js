const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles or materials", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("materials").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").set({
      userId: ALICE_UID,
      title: "Sneaky Note",
      subject: "Biology",
      fileFormat: "PDF",
      fileSizeBytes: 1024,
      processingStage: "COMPLETED",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Owner can create/update profile, blocks role escalation and extra fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Johnson",
      email: "alice@example.edu",
      role: "STUDENT",
      subscriptionTier: "FREE",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      fullName: "Alice M. Johnson",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Role escalation must fail
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      role: "ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field must fail on create
  await assertFails(
    alice.collection("users").doc("alice_other").set({
      userId: "alice_other",
      fullName: "Alice",
      email: "alice@example.edu",
      role: "STUDENT",
      subscriptionTier: "FREE",
      isVerified: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's materials and attempts", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").set({
      userId: ALICE_UID,
      title: "Linear Algebra Notes",
      subject: "Mathematics",
      fileFormat: "PDF",
      fileSizeBytes: 51200,
      processingStage: "COMPLETED",
      topics: ["Eigenvalues"],
      createdAt: past,
      updatedAt: past,
    });
  });

  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("materials").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Material, quiz, question, and attempt lifecycle with terminal lock and future timestamp rejection", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const future = new Date(Date.now() + 60000);

  // Future timestamp rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("materials").doc("mat_future").set({
      userId: ALICE_UID,
      title: "Future Material",
      subject: "Physics",
      fileFormat: "TXT",
      fileSizeBytes: 256,
      processingStage: "UPLOADING",
      createdAt: future,
      updatedAt: future,
    })
  );

  // Valid material create + list + update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("materials").doc("mat_1").set({
      userId: ALICE_UID,
      title: "Thermodynamics Ch 1",
      subject: "Physics",
      chapter: "Chapter 1",
      topic: "Entropy",
      fileFormat: "PDF",
      fileSizeBytes: 20480,
      processingStage: "COMPLETED",
      summary: "Introduction to entropy.",
      chapters: ["Chapter 1"],
      topics: ["Entropy"],
      keyDefinitions: ["Entropy measures disorder."],
      keyFormulas: ["dS = dQ / T"],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("materials").get());

  // Attempt create -> complete -> locked from subsequent update
  const attemptRef = alice.collection("users").doc(ALICE_UID).collection("attempts").doc("att_1");
  await assertSucceeds(
    attemptRef.set({
      userId: ALICE_UID,
      quizId: "quiz_1",
      quizTitle: "Entropy Quiz",
      subject: "Physics",
      totalQuestions: 5,
      correctCount: 0,
      incorrectCount: 0,
      unansweredCount: 5,
      scoreMarks: 0,
      maxMarks: 5,
      percentage: 0,
      timeSpentSeconds: 0,
      timedMode: false,
      completed: false,
      autoSubmitted: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    attemptRef.update({
      correctCount: 4,
      incorrectCount: 1,
      unansweredCount: 0,
      scoreMarks: 4,
      percentage: 80,
      timeSpentSeconds: 120,
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
      completedAt: new Date(Date.now() - 1000),
    })
  );

  // Tampering with completed attempt must fail (terminal state lock)
  await assertFails(
    attemptRef.update({
      correctCount: 5,
      scoreMarks: 5,
      percentage: 100,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Quiz questions are immutable once written", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const qRef = alice
    .collection("users")
    .doc(ALICE_UID)
    .collection("quizzes")
    .doc("quiz_1")
    .collection("questions")
    .doc("q_1");

  await assertSucceeds(
    qRef.set({
      userId: ALICE_UID,
      orderIndex: 0,
      type: "MULTIPLE_CHOICE",
      difficulty: "MEDIUM",
      prompt: "What is the SI unit of entropy?",
      options: ["J/K", "N/m", "Pa", "W"],
      correctAnswer: "J/K",
      acceptedKeywords: ["J/K"],
      explanation: "Entropy is heat divided by temperature (Joules per Kelvin).",
      chapterRef: "Chapter 1",
      topicRef: "Entropy",
      marks: 1,
      createdAt: past,
    })
  );

  await assertFails(qRef.update({ correctAnswer: "W" }));
});
