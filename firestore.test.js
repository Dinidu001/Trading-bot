const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const ADMIN_UID = "dinidu_admin_uid";
const ADMIN_EMAIL = "dinidusehan25@gmail.com";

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

test("Unauthenticated users cannot read or write users or slip_requests", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("slip_requests").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      approvedPackage: "FREE",
      subscriptionStatus: "NONE",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile: valid FREE signup succeeds; self-upgrading package or spoofed admin fails", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 2000);

  // Valid create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice Trader",
      approvedPackage: "FREE",
      subscriptionStatus: "NONE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot self-promote to PREMIUM_ALL
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      approvedPackage: "PREMIUM_ALL",
      subscriptionStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot inject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Can mark status PENDING after uploading slip
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Email spoofing test (email_verified: false cannot act as Admin)
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  await assertFails(spoofDb.collection("users").doc(ALICE_UID).get());
});

test("Slip requests: user can submit $10 LITE_BTC & $30 PREMIUM_ALL; cross-user read/tamper denied", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 3000);

  // Valid Lite ($10) slip submission
  await assertSucceeds(
    aliceDb.collection("slip_requests").doc("req_lite_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      requestedPackage: "LITE_BTC",
      amountUsd: 10,
      slipBase64: "iVBORw0KGgoAAAANSUhEUg==",
      bankReference: "PeopleBank-991",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid price tampering ($1 for PREMIUM_ALL) fails
  await assertFails(
    aliceDb.collection("slip_requests").doc("req_tamper").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      requestedPackage: "PREMIUM_ALL",
      amountUsd: 1,
      slipBase64: "iVBORw0KGgoAAAANSUhEUg==",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // User cannot pre-approve own slip on create
  await assertFails(
    aliceDb.collection("slip_requests").doc("req_preapprove").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      requestedPackage: "PREMIUM_ALL",
      amountUsd: 30,
      slipBase64: "iVBORw0KGgoAAAANSUhEUg==",
      status: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Scoped user query succeeds; unfiltered query fails for normal user
  await assertSucceeds(
    aliceDb.collection("slip_requests").where("userId", "==", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("slip_requests").get());

  // Cross-user isolation
  await assertFails(bobDb.collection("slip_requests").doc("req_lite_1").get());
  await assertFails(
    aliceDb.collection("slip_requests").doc("req_lite_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Verified Admin can list all slips, approve Premium, and unlock user profile", async () => {
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();
  const now = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      approvedPackage: "FREE",
      subscriptionStatus: "NONE",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("slip_requests").doc("req_prem_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      userName: "Alice",
      requestedPackage: "PREMIUM_ALL",
      amountUsd: 30,
      slipBase64: "iVBORw0KGgoAAAANSUhEUg==",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin lists all slip requests and users
  await assertSucceeds(adminDb.collection("slip_requests").get());
  await assertSucceeds(adminDb.collection("users").get());

  // Admin approves slip and unlocks user's PREMIUM_ALL package atomically
  const approveTime = new Date(Date.now() - 500);
  await assertSucceeds(
    adminDb.collection("slip_requests").doc("req_prem_1").update({
      status: "APPROVED",
      reviewedBy: ADMIN_EMAIL,
      reviewedAt: approveTime,
      updatedAt: approveTime,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      approvedPackage: "PREMIUM_ALL",
      subscriptionStatus: "APPROVED",
      approvedAt: approveTime,
      updatedAt: approveTime,
    })
  );

  // Even after APPROVED, user can submit another slip (status -> PENDING) without altering approvedPackage
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      subscriptionStatus: "PENDING",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
