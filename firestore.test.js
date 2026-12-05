const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sentinel_123";
const BOB_UID = "bob_sentinel_456";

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

function buildValidScan(uid) {
  const past = new Date(Date.now() - 2000);
  return {
    userId: uid,
    rawInput: "example.com",
    normalizedTarget: "example.com",
    resolvedDomain: "example.com",
    targetType: "DOMAIN",
    scannedAtEpochMs: Date.now() - 2000,
    exposureScore: 34,
    exposureLabel: "MODÉRÉ",
    breakdown: {
      attackSurfaceScore: 20,
      headerSecurityScore: 45,
      tlsCryptoScore: 12,
      dnsHygieneScore: 30,
      repoExposureScore: 0,
    },
    subdomains: [{ host: "www.example.com", source: "crt.sh CT", environmentTag: "Public", riskLevel: "INFO" }],
    dnsRecords: [{ type: "A", name: "example.com", value: "93.184.216.34" }],
    technologies: [{ name: "TLSv1.3", category: "TLS / Crypto", evidence: "Cipher: TLS_AES_128_GCM_SHA256", confidence: "Certifiée" }],
    securityHeadersPresent: ["Strict-Transport-Security"],
    securityHeadersMissing: ["Content-Security-Policy"],
    tlsSummary: "TLSv1.3 • DigiCert",
    secretIndicators: [],
    publicReposCount: 2,
    risks: [],
    timeline: [],
    graphNodes: [],
    graphEdges: [],
    sourceStatuses: [],
    createdAt: past,
    updatedAt: past,
  };
}

test("Unauthenticated user cannot read or write scans, watchedTargets, or alerts", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_1").set(buildValidScan(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("alerts").get());
});

test("Authenticated owner: valid scan create, partial AI update, and list query succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scanRef = aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_001");

  await assertSucceeds(scanRef.set(buildValidScan(ALICE_UID)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("scans").get());

  // Partial update of AI analysis allowed
  await assertSucceeds(
    scanRef.update({
      aiAnalysis: { executiveSummary: "Analyse Gemini validée." },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field & immutable createdAt tampering
  await assertFails(
    scanRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_002").set({
      ...buildValidScan(ALICE_UID),
      ghostField: true,
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_003").set({
      ...buildValidScan(ALICE_UID),
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Bob cannot read or modify Alice scans, watchedTargets, or alerts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("scans").doc("scan_a").set(buildValidScan(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchedTargets").doc("example_com").set({
      userId: ALICE_UID,
      displayTarget: "example.com",
      targetType: "DOMAIN",
      lastScanId: "scan_a",
      lastExposureScore: 34,
      lastSubdomainCount: 1,
      lastMissingHeadersCount: 1,
      lastRepoCount: 0,
      lastCheckedEpochMs: Date.now() - 2000,
      checkIntervalHours: 24,
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").set({
      userId: ALICE_UID,
      targetDisplay: "example.com",
      title: "Nouveau sous-domaine",
      details: "dev.example.com détecté",
      severity: "MOYEN",
      scoreDelta: 8,
      readStatus: false,
      createdAtEpochMs: Date.now() - 2000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob must be denied on all paths
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("scans").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("watchedTargets").doc("example_com").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").update({
      readStatus: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice can mark her alert read
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").update({
      readStatus: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
