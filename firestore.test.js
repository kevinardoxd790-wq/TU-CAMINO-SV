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

test("Unauthenticated user: cannot read, list, or create beacons or saved_links", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("beacons").doc("RV8K3P42").get());
  await assertFails(unauthDb.collection("beacons").get());
  await assertFails(
    unauthDb.collection("beacons").doc("RV8K3P42").set({
      ownerId: ALICE_UID,
      hostAlias: "Alice",
      lat: 19.4326,
      lng: -99.1332,
      accuracyM: 8.5,
      speedMps: 0.0,
      bearingDeg: 0.0,
      status: "LIVE",
      ecoMode: "EXTREME",
      seq: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("saved_links").get()
  );
});

test("Owner: valid Kotlin create & delta update payloads succeed; terminal ENDED locks updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create beacon mirroring BeaconRepository.createLiveBeacon (no @DocumentId shareCode key in map)
  await assertSucceeds(
    aliceDb.collection("beacons").doc("RV8K3P42").set({
      ownerId: ALICE_UID,
      hostAlias: "Carlos",
      lat: 19.4326,
      lng: -99.1332,
      accuracyM: 12.0,
      speedMps: 1.5,
      bearingDeg: 90.0,
      status: "LIVE",
      ecoMode: "EXTREME",
      seq: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Delta update mirroring BeaconRepository.publishPositionDelta
  await assertSucceeds(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      lat: 19.4331,
      lng: -99.1328,
      accuracyM: 9.0,
      speedMps: 3.2,
      bearingDeg: 45.0,
      seq: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampering createdAt or future timestamp
  await assertFails(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      lat: 19.434,
      lng: -99.132,
      accuracyM: 10.0,
      speedMps: 2.0,
      bearingDeg: 10.0,
      seq: 3,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Transition to ENDED
  await assertSucceeds(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      status: "ENDED",
      ecoMode: "EXTREME",
      hostAlias: "Carlos",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Terminal state lock: subsequent coordinate update must fail
  await assertFails(
    aliceDb.collection("beacons").doc("RV8K3P42").update({
      lat: 19.435,
      lng: -99.131,
      accuracyM: 10.0,
      speedMps: 2.0,
      bearingDeg: 10.0,
      seq: 4,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Follower access: can get exact shareCode doc, cannot list others or modify host beacon", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("beacons").doc("RV9M4T77").set({
      ownerId: ALICE_UID,
      hostAlias: "Alice",
      lat: 19.4326,
      lng: -99.1332,
      accuracyM: 10.0,
      speedMps: 0.0,
      bearingDeg: 0.0,
      status: "LIVE",
      ecoMode: "BALANCED",
      seq: 1,
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Bob can look up the specific shared code document directly
  await assertSucceeds(bobDb.collection("beacons").doc("RV9M4T77").get());

  // Bob CANNOT modify Alice's beacon
  await assertFails(
    bobDb.collection("beacons").doc("RV9M4T77").update({
      hostAlias: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("beacons").doc("RV9M4T77").delete());

  // Unfiltered list query must be rejected; owner-filtered query succeeds
  await assertFails(bobDb.collection("beacons").get());
  await assertFails(
    bobDb.collection("beacons").where("ownerId", "==", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("beacons").where("ownerId", "==", ALICE_UID).get()
  );
});

test("Saved links subcollection: strictly isolated per user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_links")
      .doc("RV9M4T77")
      .set({
        label: "Trabajo",
        lastLat: 19.4326,
        lastLng: -99.1332,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_links").get()
  );

  // Bob cannot read or write Alice's saved_links
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_links").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("saved_links")
      .doc("RV9M4T77")
      .delete()
  );
});
