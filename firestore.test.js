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

function buildProjectPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    name: "Android Launch Agents",
    description: "Prompt chains for Compose architecture and Play Store notes.",
    colorTag: "Cobalt",
    defaultModelId: "gemini-3.8-flash",
    defaultTemperature: 0.4,
    starred: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildPromptPayload(overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    title: "Kotlin Code Reviewer",
    projectId: "proj_1",
    chainOrder: 0,
    promptText: "Review this Compose layout for recomposition traps.",
    systemInstruction: "You are a senior Android Jetpack Compose architect.",
    modelId: "gemini-3.8-flash",
    temperature: 0.7,
    topP: 0.95,
    maxOutputTokens: 2048,
    jsonMode: false,
    starred: false,
    category: "Coding",
    lastResponsePreview: "Here are 3 key optimizations...",
    turnCount: 2,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user: denied read and write on users, projects, prompts, and messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(buildProjectPayload())
  );
});

test("StudioProject: owner CRUD, rename, star toggle, and security isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1");
  await assertSucceeds(projRef.set(buildProjectPayload()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("projects").get());

  // Rename and update project defaults
  await assertSucceeds(
    projRef.update({
      name: "Compose Refactoring Suite",
      description: "Updated description",
      colorTag: "Cyan",
      defaultModelId: "gemini-4-argon",
      defaultTemperature: 0.2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Star toggle
  await assertSucceeds(
    projRef.update({
      starred: true,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Reject ghost field
  await assertFails(
    projRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid colorTag
  await assertFails(
    projRef.update({
      colorTag: "NeonPink",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject cross-user access
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj_1").delete());
});

test("SavedPrompt & SavedMessage: project assignment, rename, atomic batch create, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const promptRef = aliceDb.collection("users").doc(ALICE_UID).collection("prompts").doc("prompt_1");
  const msg1Ref = promptRef.collection("messages").doc("msg_0");
  const msg2Ref = promptRef.collection("messages").doc("msg_1");

  const batch = aliceDb.batch();
  batch.set(promptRef, buildPromptPayload());
  batch.set(msg1Ref, {
    role: "user",
    text: "Review this Compose layout.",
    modelId: "",
    orderIndex: 0,
    createdAt: new Date(Date.now() - 1500),
  });
  batch.set(msg2Ref, {
    role: "model",
    text: "Use derivedStateOf and stable keys.",
    modelId: "gemini-3.8-flash",
    orderIndex: 1,
    createdAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertSucceeds(promptRef.collection("messages").get());

  // Reorganize prompt into a different project and rename
  await assertSucceeds(
    promptRef.update({
      title: "Compose Performance Reviewer",
      category: "Coding",
      projectId: "proj_2",
      chainOrder: 1,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Detach from deleted project
  await assertSucceeds(
    promptRef.update({
      projectId: "",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject @DocumentId `id` field inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_2")
      .set(buildPromptPayload({ id: "prompt_2" }))
  );

  // Reject invalid projectId characters
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("prompts")
      .doc("prompt_bad_proj")
      .set(buildPromptPayload({ projectId: "../bad/path" }))
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("prompts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("prompts").doc("prompt_1").delete());
});

test("ModelRunHistory: owner create/list/delete, immutable update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  const validRun = {
    modelId: "gemini-3.8-flash",
    sourceMode: "Studio",
    promptPreview: "Explain Jetpack Compose state hoisting.",
    responsePreview: "State hoisting moves state to a caller...",
    systemInstruction: "Be concise.",
    temperature: 0.7,
    topP: 0.95,
    maxOutputTokens: 2048,
    jsonMode: false,
    promptTokens: 42,
    outputTokens: 128,
    totalTokens: 170,
    latencyMs: 1240,
    status: "success",
    projectId: "",
    createdAt: now,
  };

  const runRef = aliceDb.collection("users").doc(ALICE_UID).collection("model_runs").doc("run_1");
  await assertSucceeds(runRef.set(validRun));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("model_runs").get());

  // Runs are immutable (updates rejected)
  await assertFails(runRef.update({ totalTokens: 999 }));

  // Reject negative token count or unsupported model
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("model_runs").doc("run_bad").set({
      ...validRun,
      promptTokens: -5,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("model_runs").doc("run_bad_model").set({
      ...validRun,
      modelId: "gemini-1.5-pro",
    })
  );

  // Unauthenticated and cross-user denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("model_runs").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("model_runs").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("model_runs").doc("run_1").delete());

  // Owner delete allowed
  await assertSucceeds(runRef.delete());

  // Custom third-party model run allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("model_runs").doc("run_custom").set({
      ...validRun,
      modelId: "openai/gpt-4o-mini",
    })
  );
});

test("CustomProvider: owner CRUD, HTTPS enforcement, reject secret fields, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  const validProvider = {
    name: "OpenRouter Mini",
    protocol: "OPENAI_COMPATIBLE",
    baseUrl: "https://openrouter.ai/api/v1",
    modelId: "openai/gpt-4o-mini",
    createdAt: now,
    updatedAt: now,
  };

  const providerRef = aliceDb.collection("users").doc(ALICE_UID).collection("custom_providers").doc("prov_1");
  await assertSucceeds(providerRef.set(validProvider));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("custom_providers").get());

  // Reject storing API keys or extra secret fields in Firestore
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_providers").doc("prov_secret").set({
      ...validProvider,
      apiKey: "sk-live-secret-should-fail",
    })
  );

  // Reject non-HTTPS endpoint
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_providers").doc("prov_http").set({
      ...validProvider,
      baseUrl: "http://insecure.example.com/v1",
    })
  );

  // Reject unsupported protocol
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_providers").doc("prov_proto").set({
      ...validProvider,
      protocol: "GRPC_RAW",
    })
  );

  // Owner update allowed
  await assertSucceeds(
    providerRef.update({
      name: "Anthropic Claude",
      protocol: "ANTHROPIC",
      baseUrl: "https://api.anthropic.com/v1",
      modelId: "claude-3-7-sonnet-latest",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Unauthenticated and cross-user denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("custom_providers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("custom_providers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("custom_providers").doc("prov_1").delete());

  // Owner delete allowed
  await assertSucceeds(providerRef.delete());
});

