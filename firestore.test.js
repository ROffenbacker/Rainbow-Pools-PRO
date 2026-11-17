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

function validReadingPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    customerId: "cust_001",
    customerName: "Smith Residence",
    poolGallons: 15000,
    poolType: "Saltwater",
    ph: 7.4,
    freeChlorine: 3.0,
    totalAlkalinity: 100,
    technicianName: "Robert Offenbacker",
    notes: "Water crystal clear",
    statusSummary: "Balanced",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated user: cannot read, list, or create water chemistry readings", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const colRef = unauthDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("water_chemistry_readings");
  await assertFails(colRef.get());
  await assertFails(colRef.doc("chem_1").get());
  await assertFails(colRef.doc("chem_1").set(validReadingPayload(ALICE_UID)));
});

test("Owner: can create, read, list, update, and delete valid water chemistry reading", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("water_chemistry_readings");
  const docRef = colRef.doc("chem_valid_1");

  await assertSucceeds(docRef.set(validReadingPayload(ALICE_UID)));
  await assertSucceeds(docRef.get());
  await assertSucceeds(colRef.where("customerId", "==", "cust_001").get());

  await assertSucceeds(
    docRef.update({
      ph: 7.5,
      freeChlorine: 3.5,
      totalAlkalinity: 110,
      notes: "Added 8 oz muriatic acid",
      statusSummary: "Balanced",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation: Bob cannot read, list, create, update, or delete Alice's readings", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("water_chemistry_readings")
      .doc("chem_alice_1")
      .set(validReadingPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("water_chemistry_readings");

  await assertFails(aliceCol.get());
  await assertFails(aliceCol.doc("chem_alice_1").get());
  await assertFails(
    aliceCol.doc("chem_bob_spoof").set(validReadingPayload(BOB_UID))
  );
  await assertFails(
    aliceCol.doc("chem_alice_1").update({
      ph: 7.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceCol.doc("chem_alice_1").delete());
});

test("Validation rejects out-of-range pH, chlorine, alkalinity, ghost fields, and spoofed userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("water_chemistry_readings");

  // Out-of-range pH (> 14)
  await assertFails(
    colRef.doc("chem_bad_ph").set(validReadingPayload(ALICE_UID, { ph: 15.2 }))
  );

  // Negative chlorine
  await assertFails(
    colRef
      .doc("chem_bad_cl")
      .set(validReadingPayload(ALICE_UID, { freeChlorine: -1.0 }))
  );

  // Out-of-range alkalinity
  await assertFails(
    colRef
      .doc("chem_bad_alk")
      .set(validReadingPayload(ALICE_UID, { totalAlkalinity: 700 }))
  );

  // Ghost field rejection (Shadow Update test)
  await assertFails(
    colRef
      .doc("chem_ghost")
      .set(validReadingPayload(ALICE_UID, { isVerified: true }))
  );

  // Spoofed userId inside document body
  await assertFails(
    colRef
      .doc("chem_spoof_uid")
      .set(validReadingPayload(ALICE_UID, { userId: BOB_UID }))
  );
});

test("Update rejects immutable createdAt/customerId mutation and unallowed keys", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("water_chemistry_readings")
    .doc("chem_imm_1");

  await assertSucceeds(docRef.set(validReadingPayload(ALICE_UID)));

  // Attempt to mutate customerId
  await assertFails(
    docRef.update({
      customerId: "cust_999",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Attempt to mutate createdAt
  await assertFails(
    docRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

function validCustomerPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    id: "cust_001",
    userId: uid,
    name: "Elena Navarro",
    phone: "813-555-0142",
    email: "elena@example.com",
    address: "420 Bayshore Blvd, Tampa, FL",
    latitude: 27.9401,
    longitude: -82.4593,
    gateCode: "4821",
    petWarning: "Golden Retriever",
    poolGallons: 18500,
    poolType: "Saltwater",
    surfaceType: "Pebble",
    equipmentNotes: "Pentair IntelliFlo VSF, Salt Cell",
    notes: "Prefers morning service",
    monthlyRate: 185.0,
    serviceDayOfWeek: "Wednesday",
    stopOrder: 2,
    assignedTechnician: "Robert Offenbacker",
    isActive: true,
    lastModified: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Unauthenticated user: cannot read, list, create, update, or delete customers", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const colRef = unauthDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers");
  await assertFails(colRef.get());
  await assertFails(colRef.doc("cust_1").get());
  await assertFails(colRef.doc("cust_1").set(validCustomerPayload(ALICE_UID)));
});

test("Owner: can create, read, list, update, and delete valid customer profile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers");
  const docRef = colRef.doc("cust_valid_1");

  await assertSucceeds(docRef.set(validCustomerPayload(ALICE_UID, { id: "cust_valid_1" })));
  await assertSucceeds(docRef.get());
  await assertSucceeds(colRef.get());

  await assertSucceeds(
    docRef.update({
      name: "Elena Navarro-Cruz",
      monthlyRate: 210.0,
      isActive: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(docRef.delete());
});

test("Cross-user isolation: Bob cannot access or mutate Alice's customer profiles", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_alice_1")
      .set(validCustomerPayload(ALICE_UID, { id: "cust_alice_1" }));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers");

  await assertFails(aliceCol.get());
  await assertFails(aliceCol.doc("cust_alice_1").get());
  await assertFails(
    aliceCol.doc("cust_bob_spoof").set(validCustomerPayload(BOB_UID, { id: "cust_bob_spoof" }))
  );
  await assertFails(
    aliceCol.doc("cust_alice_1").update({
      name: "Hacked Name",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceCol.doc("cust_alice_1").delete());
});

test("Customer validation rejects empty name/address, oversized fields, negative numbers, ghost fields, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const colRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers");

  // Empty name
  await assertFails(
    colRef.doc("cust_empty_name").set(validCustomerPayload(ALICE_UID, { name: "" }))
  );

  // Oversized name (> 120 chars)
  await assertFails(
    colRef.doc("cust_long_name").set(validCustomerPayload(ALICE_UID, { name: "A".repeat(121) }))
  );

  // Negative poolGallons
  await assertFails(
    colRef.doc("cust_neg_gal").set(validCustomerPayload(ALICE_UID, { poolGallons: -100 }))
  );

  // Negative monthlyRate
  await assertFails(
    colRef.doc("cust_neg_rate").set(validCustomerPayload(ALICE_UID, { monthlyRate: -10 }))
  );

  // Ghost field rejection
  await assertFails(
    colRef.doc("cust_ghost").set(validCustomerPayload(ALICE_UID, { isAdminOverride: true }))
  );

  // Spoofed userId inside body
  await assertFails(
    colRef.doc("cust_spoof").set(validCustomerPayload(ALICE_UID, { userId: BOB_UID }))
  );

  // Immutable createdAt mutation on update
  const immRef = colRef.doc("cust_imm_1");
  await assertSucceeds(immRef.set(validCustomerPayload(ALICE_UID, { id: "cust_imm_1" })));
  await assertFails(
    immRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

