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

test("Customer sync: set(..., {merge: true}) without createdAt succeeds on existing customer and heals legacy doc missing userId", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    // Seed a legacy customer document that lacks userId and createdAt
    await context
      .firestore()
      .collection("users")
      .doc(ALICE_UID)
      .collection("customers")
      .doc("cust_legacy_1")
      .set({
        id: "cust_legacy_1",
        name: "Legacy Pool Owner",
        address: "100 Old Oak Ln",
        poolGallons: 12000,
        stopOrder: 1,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const legacyRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers")
    .doc("cust_legacy_1");

  // Re-syncing via set(..., {merge: true}) matching customerToMap() heals missing userId
  const mergePayload = validCustomerPayload(ALICE_UID, {
    id: "cust_legacy_1",
    name: "Legacy Pool Owner Updated",
  });
  delete mergePayload.createdAt;
  await assertSucceeds(legacyRef.set(mergePayload, { merge: true }));

  // Subsequent re-sync preserves existing userId and succeeds
  await assertSucceeds(legacyRef.set(mergePayload, { merge: true }));

  // Attempting to spoof or mutate userId once set MUST fail
  await assertFails(
    legacyRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("settings/chemical_parameters: owner-scoped only; cross-user, legacy global company_settings, arbitrary docs, listing, deletes, and ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const aliceSettingsCol = aliceDb.collection("users").doc(ALICE_UID).collection("settings");
  const bobOnAliceSettings = bobDb.collection("users").doc(ALICE_UID).collection("settings");
  const unauthOnAliceSettings = unauthDb.collection("users").doc(ALICE_UID).collection("settings");

  // Valid owner-scoped chemical_parameters update succeeds
  await assertSucceeds(
    aliceSettingsCol.doc("chemical_parameters").set({
      liquidChlorineUnit: "gal",
      muriaticAcidUnit: "gal",
      targetChlorine: 3.0,
      targetPh: 7.4,
      targetAlkalinity: 100,
      targetSalt: 3200,
      targetCya: 50,
      saltBagWeightLbs: 40,
      updatedBy: "Robert Offenbacker",
      lastUpdatedTimestamp: Date.now(),
    })
  );
  await assertSucceeds(aliceSettingsCol.doc("chemical_parameters").get());

  // Cross-user read/write on Alice's settings MUST fail
  await assertFails(bobOnAliceSettings.doc("chemical_parameters").get());
  await assertFails(
    bobOnAliceSettings.doc("chemical_parameters").set({
      liquidChlorineUnit: "oz",
      targetPh: 7.2,
    })
  );

  // Unauthenticated access rejected
  await assertFails(unauthOnAliceSettings.doc("chemical_parameters").get());

  // Legacy global /company_settings/chemical_parameters MUST be denied (prevents cross-tenant tampering)
  await assertFails(aliceDb.collection("company_settings").doc("chemical_parameters").get());
  await assertFails(
    aliceDb.collection("company_settings").doc("chemical_parameters").set({
      liquidChlorineUnit: "gal",
      targetPh: 7.4,
    })
  );

  // Listing settings docs rejected
  await assertFails(aliceSettingsCol.get());

  // Arbitrary settings document ID rejected
  await assertFails(
    aliceSettingsCol.doc("arbitrary_secret").set({
      liquidChlorineUnit: "gal",
    })
  );

  // Ghost fields rejected on chemical_parameters
  await assertFails(
    aliceSettingsCol.doc("chemical_parameters").set({
      liquidChlorineUnit: "gal",
      injectedField: "malicious",
    })
  );

  // Out-of-range targetPh rejected
  await assertFails(
    aliceSettingsCol.doc("chemical_parameters").set({
      targetPh: 99.0,
    })
  );

  // Deleting chemical_parameters rejected
  await assertFails(aliceSettingsCol.doc("chemical_parameters").delete());
});

test("Invoices & reports rules enforce positive amount bounds and immutable userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const invCol = aliceDb.collection("users").doc(ALICE_UID).collection("invoices");

  // Valid invoice succeeds
  await assertSucceeds(
    invCol.doc("inv_001").set({
      id: "inv_001",
      userId: ALICE_UID,
      customerId: "cust_001",
      amount: 175.0,
      status: "PENDING",
      lastModified: Date.now(),
    })
  );

  // Negative amount rejected
  await assertFails(
    invCol.doc("inv_neg").set({
      id: "inv_neg",
      userId: ALICE_UID,
      customerId: "cust_001",
      amount: -50.0,
    })
  );

  // Mutating userId on existing invoice rejected
  await assertFails(
    invCol.doc("inv_001").update({
      userId: BOB_UID,
    })
  );
});

test("stripe_config: rejects non-empty Stripe secretKey server-side while allowing empty secretKey and business settings", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const cfgRef = aliceDb.collection("users").doc(ALICE_UID).collection("stripe_config").doc("1");

  // Valid stripe_config without secretKey (empty string) succeeds
  await assertSucceeds(
    cfgRef.set({
      id: 1,
      userId: ALICE_UID,
      companyName: "Rainbow Pools",
      companyEmail: "dispatch@rainbowpools.example",
      publishableKey: "pk_live_public_only",
      secretKey: "",
      masterPin: "4321",
      lastModified: Date.now(),
    })
  );

  // Attempting to store a real Stripe secretKey in Firestore MUST be rejected by rules
  await assertFails(
    cfgRef.set({
      id: 1,
      userId: ALICE_UID,
      companyName: "Rainbow Pools",
      secretKey: "sk_live_never_allow_in_firestore",
      lastModified: Date.now(),
    })
  );

  // Cross-user read/write blocked
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("stripe_config").doc("1").get()
  );
});

test("technicians, route_stops, and backups/desktop_state enforce owner isolation and valid schemas", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Valid technician create & read
  const techRef = aliceDb.collection("users").doc(ALICE_UID).collection("technicians").doc("tech_001");
  await assertSucceeds(
    techRef.set({
      id: "tech_001",
      userId: ALICE_UID,
      name: "Alex Rivera",
      pin: "1234",
      phone: "813-555-0192",
      truckNumber: "Truck #2",
      startLat: 27.95,
      startLon: -82.45,
      lastModified: Date.now(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("technicians").doc("tech_001").get()
  );

  // Valid route_stop create & update
  const stopRef = aliceDb.collection("users").doc(ALICE_UID).collection("route_stops").doc("stop_001");
  await assertSucceeds(
    stopRef.set({
      id: "stop_001",
      userId: ALICE_UID,
      customerId: "cust_001",
      dayOfWeek: "Tuesday",
      stopOrder: 1,
      isCompleted: true,
      notes: "Completed cleanly",
      lastModified: Date.now(),
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("route_stops").doc("stop_001").get()
  );

  // Valid backups/desktop_state route_notes dispatch sync (owner allowed, cross-user & unauth denied)
  const backupRef = aliceDb.collection("users").doc(ALICE_UID).collection("backups").doc("desktop_state");
  await assertSucceeds(
    backupRef.set({
      route_notes: [
        {
          id: "rnote_001",
          dayOfWeek: "Tuesday",
          technicianName: "Alex Rivera",
          statusTag: "Route Update",
          message: "[Rainbow Pools] Tuesday Route Update for Alex Rivera (5 stops)",
          source: "ROUTE_DISPATCH_ALERT",
          isResolved: false,
          createdAtMillis: Date.now(),
        },
      ],
      updatedAt: Date.now(),
    })
  );
  await assertSucceeds(backupRef.get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("desktop_state").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("backups").doc("desktop_state").set({ hijacked: true })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("backups").doc("desktop_state").get()
  );
});

test("tech_live_locations: owner-scoped with strict schema; legacy top-level path, cross-user access, and out-of-range coordinates rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const aliceLocRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("tech_live_locations")
    .doc("alex_rivera");

  const validPayload = {
    userId: ALICE_UID,
    technicianName: "Alex Rivera",
    latitude: 27.9506,
    longitude: -82.4572,
    speedMph: 32.5,
    totalMilesDrivenToday: 18.4,
    isTrackingActive: true,
    lastUpdatedTimestamp: Date.now(),
  };

  // Owner valid write & read succeed
  await assertSucceeds(aliceLocRef.set(validPayload));
  await assertSucceeds(aliceLocRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tech_live_locations").get()
  );

  // Legacy global /tech_live_locations path MUST be denied
  await assertFails(
    aliceDb.collection("tech_live_locations").doc("alex_rivera").set(validPayload)
  );

  // Cross-user and unauthenticated access MUST fail
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tech_live_locations").doc("alex_rivera").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tech_live_locations").doc("alex_rivera").set(validPayload)
  );

  // Invalid coordinates, spoofed userId, and ghost fields rejected
  await assertFails(
    aliceLocRef.set({ ...validPayload, latitude: 120.0 })
  );
  await assertFails(
    aliceLocRef.set({ ...validPayload, userId: BOB_UID })
  );
  await assertFails(
    aliceLocRef.set({ ...validPayload, secretKey: "sk_live_bad" })
  );
});

test("backups hardening: allows desktop_state and latest with valid subcollections; rejects arbitrary backup docs, unknown subcollections, and embedded secrets", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const backupsCol = aliceDb.collection("users").doc(ALICE_UID).collection("backups");

  // Valid latest metadata (matching Android BackupManager.backupAllToCloud) & valid stripe_config/pool_equipment backups succeed
  await assertSucceeds(
    backupsCol.doc("latest").set({
      lastBackupTimestamp: Date.now(),
      customerCount: 12,
      bodyOfWaterCount: 14,
      poolEquipmentCount: 9,
      reportCount: 40,
      invoiceCount: 18,
      chemicalCount: 6,
      technicianCount: 3,
      routeStopCount: 25,
      waterChemistryCount: 30,
      workOrdersCount: 5,
      workOrdersJson: "[]",
      routeNotesCount: 2,
      routeNotesJson: "[]",
      companyParametersJson: "{}",
      directFundingJson: "{}",
      weeklyTargetsJson: "{}",
      platformUpgradesJson: "{\"suite_state_tenant_rainbow_pools\":\"{}\"}",
      syncMode: "DELTA_BATCH",
      uploadedDeltaCount: 7,
      status: "COMPLETED",
      backupBy: "owner@rainbowpools.example",
    })
  );
  await assertSucceeds(
    backupsCol.doc("latest").collection("pool_equipment").doc("eq_pump_1").set({
      id: "eq_pump_1",
      userId: ALICE_UID,
      customerId: "cust_1",
      category: "Pump",
      manufacturer: "Pentair",
      modelNumber: "IntelliFlo3 VSF",
      lastModified: Date.now(),
    })
  );
  await assertFails(
    backupsCol.doc("latest").set({
      lastBackupTimestamp: Date.now(),
      syncMode: "INVALID_MODE",
      status: "COMPLETED",
    })
  );
  await assertSucceeds(
    backupsCol.doc("latest").collection("stripe_config").doc("1").set({
      id: 1,
      companyName: "Rainbow Pools",
      secretKey: "",
    })
  );

  // Reject arbitrary backup document IDs
  await assertFails(
    backupsCol.doc("arbitrary_dump").set({ leaked: true })
  );

  // Owner can sync workOrdersJson + deletedWorkOrderIds + routeNotesJson to backups/desktop_state
  await assertSucceeds(
    backupsCol.doc("desktop_state").set({
      userId: ALICE_UID,
      workOrdersJson: "[]",
      deletedWorkOrderIds: ["wo_deleted_1", "wo_deleted_2"],
      routeNotesJson: "[]",
      deletedRouteNoteIds: ["rnote_deleted_1"],
      updatedAtMillis: Date.now(),
    }, { merge: true })
  );

  // Reject ghost fields or secretKey in desktop_state
  await assertFails(
    backupsCol.doc("desktop_state").set({
      userId: ALICE_UID,
      secretKey: "sk_live_bypass_attempt",
      updatedAtMillis: Date.now(),
    })
  );

  // Reject non-empty Stripe secretKey or smtpPassword in backups/latest subcollection
  await assertFails(
    backupsCol.doc("latest").collection("stripe_config").doc("1").set({
      id: 1,
      companyName: "Rainbow Pools",
      secretKey: "sk_live_should_never_be_backed_up",
    })
  );
  await assertFails(
    backupsCol.doc("latest").collection("customers").doc("cust_1").set({
      id: "cust_1",
      smtpPassword: "app-password-leak",
    })
  );

  // Reject unknown subcollection under backups/latest
  await assertFails(
    backupsCol.doc("latest").collection("arbitrary_secrets").doc("doc_1").set({
      data: "nope",
    })
  );
});

test("Service reports: accepts compact synced photoDataUrl proof and rejects oversized photoDataUrl", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const reportsCol = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("service_reports");

  const validPayload = {
    id: "rep_cust_001_20261128",
    userId: ALICE_UID,
    customerId: "cust_001",
    customerName: "Elena Navarro",
    address: "420 Bayshore Blvd, Tampa, FL",
    technicianName: "Robert Offenbacker",
    pH: 7.4,
    freeChlorine: 3.0,
    photoUri: "file:///data/user/0/com.aistudio.poolcrm.vqrkz/files/service_photos/proof.jpg",
    photoDataUrl: "data:image/jpeg;base64," + "A".repeat(1024),
    lastModified: Date.now(),
  };

  await assertSucceeds(reportsCol.doc("rep_cust_001_20261128").set(validPayload));

  // Oversized photoDataUrl (> 250,000 chars) must be rejected
  await assertFails(
    reportsCol.doc("rep_cust_001_20261129").set({
      ...validPayload,
      id: "rep_cust_001_20261129",
      photoDataUrl: "data:image/jpeg;base64," + "A".repeat(250001),
    })
  );
});

// =============================================================================
// MULTI-TENANT COMMERCIAL SAAS ISOLATION, RBAC & PLATFORM PRIVACY TESTS
// =============================================================================

const TENANT_RAINBOW = "tenant_rainbow_pools";
const TENANT_SUNCOAST = "tenant_suncoast_aquatics";
const RAINBOW_OWNER_UID = "rainbow_owner_uid";
const RAINBOW_TECH_UID = "rainbow_tech_uid";
const SUNCOAST_OWNER_UID = "suncoast_owner_uid";
const PLATFORM_ADMIN_UID = "platform_admin_uid";

async function seedMultiTenantFixtures() {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();

    // Platform administrator registry
    await db
      .collection("platform_admin")
      .doc("access")
      .collection("admins")
      .doc(PLATFORM_ADMIN_UID)
      .set({ isActive: true, email: "ops@platform.example" });

    // Tenant 1: Rainbow Pools (Founding Tenant)
    await db.collection("tenants").doc(TENANT_RAINBOW).set({
      id: TENANT_RAINBOW,
      ownerUid: RAINBOW_OWNER_UID,
      name: "Rainbow Pools",
      subscriptionTier: "COMMERCIAL_ENTERPRISE",
      subscriptionStatus: "ACTIVE",
      isFoundingTenant: true,
    });
    await db
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("members")
      .doc(RAINBOW_OWNER_UID)
      .set({
        tenantId: TENANT_RAINBOW,
        userId: RAINBOW_OWNER_UID,
        role: "COMPANY_OWNER",
        status: "ACTIVE",
      });
    await db
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("members")
      .doc(RAINBOW_TECH_UID)
      .set({
        tenantId: TENANT_RAINBOW,
        userId: RAINBOW_TECH_UID,
        role: "FIELD_TECHNICIAN",
        status: "ACTIVE",
      });

    // Seed Rainbow Pools commercial customer + body of water + invoice
    await db
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("customers")
      .doc("cust_hoa_1")
      .set({
        id: "cust_hoa_1",
        tenantId: TENANT_RAINBOW,
        name: "Bayshore Resort HOA",
        address: "900 Bayshore Dr, Tampa, FL",
        propertyType: "COMMERCIAL",
        commercialFacilityName: "Bayshore Club",
      });
    await db
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("invoices")
      .doc("inv_rb_1")
      .set({
        id: "inv_rb_1",
        tenantId: TENANT_RAINBOW,
        customerId: "cust_hoa_1",
        amount: 1250.0,
        status: "PENDING",
      });

    // Tenant 2: Suncoast Aquatics
    await db.collection("tenants").doc(TENANT_SUNCOAST).set({
      id: TENANT_SUNCOAST,
      ownerUid: SUNCOAST_OWNER_UID,
      name: "Suncoast Aquatics",
      subscriptionTier: "GROWTH",
      subscriptionStatus: "ACTIVE",
      isFoundingTenant: false,
    });
    await db
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("members")
      .doc(SUNCOAST_OWNER_UID)
      .set({
        tenantId: TENANT_SUNCOAST,
        userId: SUNCOAST_OWNER_UID,
        role: "COMPANY_OWNER",
        status: "ACTIVE",
      });
    await db
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("customers")
      .doc("cust_sc_1")
      .set({
        id: "cust_sc_1",
        tenantId: TENANT_SUNCOAST,
        name: "Suncoast Resident",
        address: "101 Gulf Blvd, Clearwater, FL",
      });
  });
}

test("Multi-tenant isolation: Suncoast owner cannot read, list, write, or delete any Rainbow Pools records", async () => {
  await seedMultiTenantFixtures();
  const suncoastDb = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore();
  const rainbowTenant = suncoastDb.collection("tenants").doc(TENANT_RAINBOW);

  await assertFails(rainbowTenant.get());
  await assertFails(rainbowTenant.collection("customers").get());
  await assertFails(rainbowTenant.collection("customers").doc("cust_hoa_1").get());
  await assertFails(
    rainbowTenant.collection("customers").doc("cust_injected").set({
      id: "cust_injected",
      tenantId: TENANT_RAINBOW,
      name: "Injected",
      address: "123 Hacked Way",
    })
  );
  await assertFails(rainbowTenant.collection("customers").doc("cust_hoa_1").delete());
  await assertFails(rainbowTenant.collection("invoices").doc("inv_rb_1").get());
});

test("Tenant RBAC: Field technician can read customers & submit service reports/bodies_of_water, but CANNOT delete customers, modify invoices, or edit branding settings", async () => {
  await seedMultiTenantFixtures();
  const techDb = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(RAINBOW_OWNER_UID).firestore();

  const techRainbow = techDb.collection("tenants").doc(TENANT_RAINBOW);
  const ownerRainbow = ownerDb.collection("tenants").doc(TENANT_RAINBOW);

  // Field tech CAN read customers, add/update service reports, and log commercial bodies of water
  await assertSucceeds(techRainbow.collection("customers").doc("cust_hoa_1").get());
  await assertSucceeds(
    techRainbow
      .collection("customers")
      .doc("cust_hoa_1")
      .collection("bodies_of_water")
      .doc("bow_main_pool")
      .set({
        id: "bow_main_pool",
        tenantId: TENANT_RAINBOW,
        customerId: "cust_hoa_1",
        name: "Main Competition Pool",
        waterType: "POOL",
        gallons: 85000,
      })
  );
  await assertSucceeds(
    techRainbow.collection("service_reports").doc("rep_hoa_20261129").set({
      id: "rep_hoa_20261129",
      tenantId: TENANT_RAINBOW,
      customerId: "cust_hoa_1",
      pH: 7.4,
      freeChlorine: 3.2,
    })
  );

  // Field tech CANNOT delete customers, create/delete customers, read/write invoices, or change branding settings
  await assertFails(techRainbow.collection("customers").doc("cust_hoa_1").delete());
  await assertFails(
    techRainbow.collection("customers").doc("cust_new_by_tech").set({
      id: "cust_new_by_tech",
      tenantId: TENANT_RAINBOW,
      name: "Unauthorized Customer",
      address: "999 Blocked St",
    })
  );
  await assertFails(techRainbow.collection("invoices").doc("inv_rb_1").get());
  await assertFails(
    techRainbow.collection("invoices").doc("inv_tech").set({
      id: "inv_tech",
      tenantId: TENANT_RAINBOW,
      amount: 500.0,
    })
  );
  await assertFails(
    techRainbow.collection("settings").doc("branding").set({
      companyName: "Hijacked Pools",
      primaryColorHex: "#FF0000",
    })
  );

  // Field tech CANNOT escalate their own role in members/
  await assertFails(
    techRainbow.collection("members").doc(RAINBOW_TECH_UID).update({
      role: "COMPANY_OWNER",
    })
  );

  // Company owner CAN manage invoices, settings/branding, and delete records
  await assertSucceeds(ownerRainbow.collection("invoices").doc("inv_rb_1").get());
  await assertSucceeds(
    ownerRainbow.collection("settings").doc("branding").set({
      companyName: "Rainbow Pools",
      primaryColorHex: "#0288D1",
      secondaryColorHex: "#00ACC1",
      isCustomThemeEnabled: false,
    })
  );
  await assertSucceeds(
    ownerRainbow
      .collection("customers")
      .doc("cust_hoa_1")
      .collection("bodies_of_water")
      .doc("bow_main_pool")
      .delete()
  );
});

test("Platform Admin privacy boundary: Platform admin can manage tenant metadata & announcements, but is STRICTLY DENIED access to private customer PII", async () => {
  await seedMultiTenantFixtures();
  const adminDb = testEnv.authenticatedContext(PLATFORM_ADMIN_UID).firestore();
  const techDb = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore();

  // Platform admin CAN list tenants, read/update tenant subscription status, and post announcements
  await assertSucceeds(adminDb.collection("tenants").get());
  await assertSucceeds(adminDb.collection("tenants").doc(TENANT_SUNCOAST).get());
  await assertSucceeds(
    adminDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      subscriptionStatus: "TRIALING",
    })
  );
  await assertSucceeds(
    adminDb
      .collection("platform_admin")
      .doc("announcements")
      .collection("items")
      .doc("ann_001")
      .set({
        title: "Scheduled Maintenance",
        body: "Zero-downtime upgrade tonight.",
      })
  );

  // Regular authenticated tenant users can read announcements, but CANNOT write them
  await assertSucceeds(
    techDb
      .collection("platform_admin")
      .doc("announcements")
      .collection("items")
      .doc("ann_001")
      .get()
  );
  await assertFails(
    techDb
      .collection("platform_admin")
      .doc("announcements")
      .collection("items")
      .doc("ann_spoof")
      .set({ title: "Spoofed" })
  );

  // CRITICAL: Platform admin CANNOT read or list private customer PII or invoices
  await assertFails(
    adminDb.collection("tenants").doc(TENANT_RAINBOW).collection("customers").get()
  );
  await assertFails(
    adminDb.collection("tenants").doc(TENANT_RAINBOW).collection("customers").doc("cust_hoa_1").get()
  );
  await assertFails(
    adminDb.collection("tenants").doc(TENANT_RAINBOW).collection("invoices").doc("inv_rb_1").get()
  );
});

test("Legacy Rainbow Pools customer rules accept new optional tenantId and commercial property fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const docRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("customers")
    .doc("cust_comm_1");

  await assertSucceeds(
    docRef.set(
      validCustomerPayload(ALICE_UID, {
        id: "cust_comm_1",
        tenantId: TENANT_RAINBOW,
        propertyType: "COMMERCIAL",
        commercialFacilityName: "Bayshore Aquatic Center",
        pumpRoomCode: "PR-409#",
      })
    )
  );
  await assertSucceeds(docRef.get());
});

test("Phase 4/5 Entitlement Lock: Company owner CANNOT self-upgrade subscriptionTier, limits, or isFoundingTenant; Platform Admin CAN", async () => {
  await seedMultiTenantFixtures();
  const ownerDb = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore();
  const platformDb = testEnv.authenticatedContext(PLATFORM_ADMIN_UID).firestore();

  // Owner CAN update non-entitlement company metadata (name/phone)
  await assertSucceeds(
    ownerDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      name: "Suncoast Aquatics LLC",
      phone: "727-555-0199",
    })
  );

  // Owner CANNOT self-escalate subscriptionTier, subscriptionStatus, limits, or isFoundingTenant
  await assertFails(
    ownerDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      subscriptionTier: "COMMERCIAL_ENTERPRISE",
    })
  );
  await assertFails(
    ownerDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      subscriptionStatus: "ACTIVE",
      limits: { maxCustomers: 99999, maxTechnicians: 999, allowCommercialPools: true },
    })
  );
  await assertFails(
    ownerDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      isFoundingTenant: true,
    })
  );

  // New tenant creation by regular user CANNOT claim isFoundingTenant: true or COMMERCIAL_ENTERPRISE
  await assertFails(
    ownerDb.collection("tenants").doc("tenant_spoof_founder").set({
      id: "tenant_spoof_founder",
      ownerUid: SUNCOAST_OWNER_UID,
      name: "Spoof Founder",
      isFoundingTenant: true,
      subscriptionTier: "COMMERCIAL_ENTERPRISE",
      subscriptionStatus: "ACTIVE",
    })
  );
  await assertSucceeds(
    ownerDb.collection("tenants").doc("tenant_legit_trial").set({
      id: "tenant_legit_trial",
      ownerUid: SUNCOAST_OWNER_UID,
      name: "Legit Trial Pools",
      isFoundingTenant: false,
      subscriptionTier: "SOLO",
      subscriptionStatus: "TRIALING",
    })
  );

  // Platform admin CAN update tier, status, and limits
  await assertSucceeds(
    platformDb.collection("tenants").doc(TENANT_SUNCOAST).update({
      subscriptionTier: "COMMERCIAL_ENTERPRISE",
      subscriptionStatus: "ACTIVE",
      limits: {
        maxTechnicians: 100,
        maxCustomers: 10000,
        allowCommercialPools: true,
        allowDirectEmail: true,
        allowGeminiAi: true,
      },
    })
  );
});

test("Phase 4 Commercial Telemetry & Immutable Audit Logs: validates flowRateGpm/filterPressurePsi and enforces append-only audit_logs", async () => {
  await seedMultiTenantFixtures();
  const techDb = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(RAINBOW_OWNER_UID).firestore();
  const platformDb = testEnv.authenticatedContext(PLATFORM_ADMIN_UID).firestore();

  // Valid commercial multi-body service report succeeds
  await assertSucceeds(
    techDb
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("service_reports")
      .doc("rep_comm_valid_1")
      .set({
        id: "rep_comm_valid_1",
        tenantId: TENANT_RAINBOW,
        customerId: "cust_hoa_1",
        bodyOfWaterId: "bow_main",
        bodyOfWaterName: "Main Lap Pool",
        pH: 7.4,
        freeChlorine: 3.5,
        flowRateGpm: 185.0,
        filterPressurePsi: 18.0,
      })
  );

  // Negative flowRateGpm or out-of-range filterPressurePsi rejected
  await assertFails(
    techDb
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("service_reports")
      .doc("rep_comm_bad_flow")
      .set({
        id: "rep_comm_bad_flow",
        tenantId: TENANT_RAINBOW,
        customerId: "cust_hoa_1",
        flowRateGpm: -25.0,
      })
  );
  await assertFails(
    techDb
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("service_reports")
      .doc("rep_comm_bad_psi")
      .set({
        id: "rep_comm_bad_psi",
        tenantId: TENANT_RAINBOW,
        customerId: "cust_hoa_1",
        filterPressurePsi: 999.0,
      })
  );

  // Append-only tenant audit logs: members can create, owners can read, nobody can update/delete
  const auditRef = ownerDb
    .collection("tenants")
    .doc(TENANT_RAINBOW)
    .collection("audit_logs")
    .doc("aud_001");
  await assertSucceeds(
    auditRef.set({
      id: "aud_001",
      tenantId: TENANT_RAINBOW,
      actorUid: RAINBOW_OWNER_UID,
      action: "INVITATION_CREATED",
      summary: "Invited field tech",
      createdAt: Date.now(),
    })
  );
  await assertSucceeds(auditRef.get());
  await assertFails(auditRef.update({ summary: "Tampered" }));
  await assertFails(auditRef.delete());

  // Platform admin immutable audit log
  const platAuditRef = platformDb
    .collection("platform_admin")
    .doc("audit_logs")
    .collection("entries")
    .doc("plog_001");
  await assertSucceeds(
    platAuditRef.set({
      id: "plog_001",
      actorUid: PLATFORM_ADMIN_UID,
      action: "TENANT_ENTITLEMENT_UPDATED",
      summary: "Upgraded Suncoast",
      createdAt: Date.now(),
    })
  );
  await assertFails(platAuditRef.update({ summary: "Erased" }));
  await assertFails(platAuditRef.delete());
});

test("Phase 4 Team Invitation Claim Flow: invited user can claim exact assigned role, cannot escalate role or hijack another email's invite", async () => {
  await seedMultiTenantFixtures();
  const INVITED_UID = "invited_manager_uid";
  const INTRUDER_UID = "intruder_uid";

  const ownerDb = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore();
  const unverifiedInvitedDb = testEnv
    .authenticatedContext(INVITED_UID, { email: "manager@suncoast.com", email_verified: false })
    .firestore();
  const invitedDb = testEnv
    .authenticatedContext(INVITED_UID, { email: "manager@suncoast.com", email_verified: true })
    .firestore();
  const intruderDb = testEnv
    .authenticatedContext(INTRUDER_UID, { email: "hacker@evil.com", email_verified: true })
    .firestore();

  // Owner creates pending invitation for manager@suncoast.com as COMPANY_MANAGER
  const inviteRef = ownerDb
    .collection("tenants")
    .doc(TENANT_SUNCOAST)
    .collection("invitations")
    .doc("inv_mgr_001");
  await assertSucceeds(
    inviteRef.set({
      id: "inv_mgr_001",
      tenantId: TENANT_SUNCOAST,
      email: "manager@suncoast.com",
      role: "COMPANY_MANAGER",
      status: "PENDING",
    })
  );

  // Intruder with wrong email CANNOT read or claim the invitation
  await assertFails(
    intruderDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("invitations")
      .doc("inv_mgr_001")
      .get()
  );
  await assertFails(
    intruderDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("members")
      .doc(INTRUDER_UID)
      .set({
        tenantId: TENANT_SUNCOAST,
        userId: INTRUDER_UID,
        role: "COMPANY_MANAGER",
        status: "ACTIVE",
        inviteId: "inv_mgr_001",
      })
  );

  // Invited user CANNOT escalate to COMPANY_OWNER when claiming COMPANY_MANAGER invite
  await assertFails(
    invitedDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("members")
      .doc(INVITED_UID)
      .set({
        tenantId: TENANT_SUNCOAST,
        userId: INVITED_UID,
        role: "COMPANY_OWNER",
        status: "ACTIVE",
        inviteId: "inv_mgr_001",
      })
  );

  // Unverified email CANNOT claim the invitation (RULE-01)
  await assertFails(
    unverifiedInvitedDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("members")
      .doc(INVITED_UID)
      .set({
        tenantId: TENANT_SUNCOAST,
        userId: INVITED_UID,
        role: "COMPANY_MANAGER",
        status: "ACTIVE",
        inviteId: "inv_mgr_001",
      })
  );

  // Invited user CAN read their invite, claim COMPANY_MANAGER membership, and mark invite ACCEPTED
  await assertSucceeds(
    invitedDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("invitations")
      .doc("inv_mgr_001")
      .get()
  );
  await assertSucceeds(
    invitedDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("members")
      .doc(INVITED_UID)
      .set({
        tenantId: TENANT_SUNCOAST,
        userId: INVITED_UID,
        role: "COMPANY_MANAGER",
        status: "ACTIVE",
        inviteId: "inv_mgr_001",
      })
  );
  await assertSucceeds(
    invitedDb
      .collection("tenants")
      .doc(TENANT_SUNCOAST)
      .collection("invitations")
      .doc("inv_mgr_001")
      .update({
        status: "ACCEPTED",
        acceptedByUid: INVITED_UID,
        acceptedAt: Date.now(),
      })
  );
});

test("Company Chat: owner and tenant technicians can create side-chats, send messages, react, while unauthenticated & cross-tenant access are denied", async () => {
  await seedMultiTenantFixtures();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const rainbowTechDb = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore();
  const suncoastOwnerDb = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore();

  const nowTs = new Date(Date.now() - 1000);
  const nowMs = Date.now();

  const userChannel = {
    userId: ALICE_UID,
    name: "North Route Side-Chat",
    channelType: "SIDE_CHAT",
    topic: "Truck #1 and #2 handoffs",
    createdById: "tech_001",
    createdByName: "Robert Offenbacker",
    memberIds: ["tech_001", "tech_002"],
    memberNames: ["Robert Offenbacker", "Alex Martinez"],
    lastMessagePreview: "Grabbing extra acid",
    lastMessageSender: "Robert Offenbacker",
    lastMessageAt: nowMs,
    createdAtMillis: nowMs,
    updatedAt: nowTs,
  };

  const userMsg = {
    userId: ALICE_UID,
    channelId: "ch_side_north",
    senderId: "tech_001",
    senderName: "Robert Offenbacker",
    senderTruck: "Truck #1",
    text: "Anyone near Bayshore with extra muriatic acid?",
    reactions: {},
    timestampMillis: nowMs,
    updatedAt: nowTs,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_channels").doc("ch_side_north").set(userChannel)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_001").set(userMsg)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_001").update({
      reactions: { "👍": ["Alex Martinez"] },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating message text or injecting ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_001").update({
      text: "Tampered text",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_channels").doc("ch_ghost").set({
      ...userChannel,
      ghostField: true,
    })
  );

  // Unauthenticated & cross-user reads/writes are strictly denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chat_channels").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chat_messages").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_spoof").set({
      ...userMsg,
      userId: BOB_UID,
    })
  );

  // Tenant member (field tech) can create a channel & post messages inside their own tenant
  const tenantChannel = {
    tenantId: TENANT_RAINBOW,
    name: "# Repairs & Parts",
    channelType: "PUBLIC",
    topic: "Parts and troubleshooting",
    createdById: "tech_002",
    createdByName: "Alex Martinez",
    memberIds: [],
    memberNames: [],
    lastMessagePreview: "",
    lastMessageSender: "",
    lastMessageAt: nowMs,
    createdAtMillis: nowMs,
    updatedAt: nowTs,
  };
  await assertSucceeds(
    rainbowTechDb.collection("tenants").doc(TENANT_RAINBOW).collection("chat_channels").doc("ch_repairs").set(tenantChannel)
  );
  await assertSucceeds(
    rainbowTechDb.collection("tenants").doc(TENANT_RAINBOW).collection("chat_messages").doc("msg_t1").set({
      tenantId: TENANT_RAINBOW,
      channelId: "ch_repairs",
      senderId: "tech_002",
      senderName: "Alex Martinez",
      senderTruck: "Truck #2",
      text: "Replaced O-ring on Pentair IntelliFlo at stop #3.",
      reactions: {},
      timestampMillis: nowMs,
      updatedAt: nowTs,
    })
  );

  // Cross-tenant owner CANNOT read or post into Rainbow Pools company chat
  await assertFails(
    suncoastOwnerDb.collection("tenants").doc(TENANT_RAINBOW).collection("chat_channels").get()
  );
  await assertFails(
    suncoastOwnerDb.collection("tenants").doc(TENANT_RAINBOW).collection("chat_messages").get()
  );
});

test("Priority 5 Cross-Tenant & RBAC: isolates pool_equipment, service_qa_reviews, automation_rules, automation_executions, attempts, and AI gateway settings", async () => {
  await seedMultiTenantFixtures();
  const ownerDb = testEnv.authenticatedContext(RAINBOW_OWNER_UID).firestore();
  const techDb = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore();
  const rivalDb = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore();

  const ownerRainbow = ownerDb.collection("tenants").doc(TENANT_RAINBOW);
  const techRainbow = techDb.collection("tenants").doc(TENANT_RAINBOW);
  const rivalOnRainbow = rivalDb.collection("tenants").doc(TENANT_RAINBOW);

  // 1. Pool Equipment: tenant tech can write, rival tenant cannot read or write
  await assertSucceeds(
    techRainbow.collection("pool_equipment").doc("eq_p5_1").set({
      id: "eq_p5_1",
      tenantId: TENANT_RAINBOW,
      customerId: "cust_hoa_1",
      category: "PUMP",
      manufacturer: "Pentair",
      lastModified: Date.now(),
    })
  );
  await assertFails(rivalOnRainbow.collection("pool_equipment").doc("eq_p5_1").get());
  await assertFails(
    rivalOnRainbow.collection("pool_equipment").doc("eq_spoof").set({
      id: "eq_spoof",
      tenantId: TENANT_RAINBOW,
      customerId: "cust_hoa_1",
      category: "PUMP",
    })
  );

  // 2. Service QA Reviews: non-punitive policy enforced; tech can create, only admin can update, rival denied
  await assertSucceeds(
    techRainbow.collection("service_qa_reviews").doc("qa_p5_1").set({
      id: "qa_p5_1",
      tenantId: TENANT_RAINBOW,
      reportId: "rep_1",
      customerId: "cust_hoa_1",
      severity: "WARNING",
      reviewStatus: "PENDING_REVIEW",
      nonPunitivePolicyEnforced: true,
    })
  );
  await assertFails(
    techRainbow.collection("service_qa_reviews").doc("qa_p5_1").update({
      reviewStatus: "APPROVED",
    })
  );
  await assertSucceeds(
    ownerRainbow.collection("service_qa_reviews").doc("qa_p5_1").update({
      reviewStatus: "COACHING_NOTE",
      nonPunitivePolicyEnforced: true,
    })
  );
  await assertFails(rivalOnRainbow.collection("service_qa_reviews").doc("qa_p5_1").get());

  // 3. Automation Rules & Executions: tech cannot edit rules or approve/run sensitive executions; terminal executions & attempts immutable; rival denied
  await assertSucceeds(
    ownerRainbow.collection("automation_rules").doc("rule_p5_1").set({
      id: "rule_p5_1",
      tenantId: TENANT_RAINBOW,
      name: "Overdue Invoice Reminder",
      triggerType: "INVOICE_OVERDUE",
      actionType: "QUEUE_CUSTOMER_NOTIFICATION",
      requiresAdminApproval: true,
      isEnabled: true,
    })
  );
  await assertFails(
    techRainbow.collection("automation_rules").doc("rule_p5_tech").set({
      id: "rule_p5_tech",
      tenantId: TENANT_RAINBOW,
      name: "Unauthorized Rule",
      triggerType: "INVOICE_OVERDUE",
      actionType: "CREATE_INVOICE_DRAFT",
    })
  );
  await assertFails(rivalOnRainbow.collection("automation_rules").doc("rule_p5_1").get());

  // Sensitive execution MUST start in AWAITING_APPROVAL (creating directly as SUCCEEDED/RUNNING fails)
  await assertFails(
    techRainbow.collection("automation_executions").doc("aex_direct_exec").set({
      id: "aex_direct_exec",
      tenantId: TENANT_RAINBOW,
      ruleId: "rule_p5_1",
      actionType: "QUEUE_CUSTOMER_NOTIFICATION",
      idempotencyKey: "rule_p5_1__inv_1__2026-12-09",
      status: "SUCCEEDED",
      requiresAuthorization: true,
    })
  );
  await assertSucceeds(
    techRainbow.collection("automation_executions").doc("aex_p5_sens").set({
      id: "aex_p5_sens",
      tenantId: TENANT_RAINBOW,
      ruleId: "rule_p5_1",
      actionType: "QUEUE_CUSTOMER_NOTIFICATION",
      idempotencyKey: "rule_p5_1__inv_1__2026-12-09",
      status: "AWAITING_APPROVAL",
      requiresAuthorization: true,
    })
  );
  // Field tech CANNOT execute sensitive automation; Rival CANNOT read or mutate it
  await assertFails(
    techRainbow.collection("automation_executions").doc("aex_p5_sens").update({
      status: "RUNNING",
      authorizedBy: "FieldTech",
      authorizedAtMillis: Date.now(),
    })
  );
  await assertFails(rivalOnRainbow.collection("automation_executions").doc("aex_p5_sens").get());

  // Client admins CANNOT forge RUNNING leases or claimTokens directly (RULE-02: server-only Cloud Functions)
  await assertFails(
    ownerRainbow.collection("automation_executions").doc("aex_p5_sens").update({
      status: "RUNNING",
      authorizedBy: "Rainbow Owner",
      authorizedAtMillis: Date.now(),
      claimToken: "clm_owner_1",
    })
  );
  // Client admins CAN approve a sensitive execution using the allowlisted approval fields
  await assertSucceeds(
    ownerRainbow.collection("automation_executions").doc("aex_p5_sens").update({
      status: "APPROVED",
      approvedByUid: RAINBOW_OWNER_UID,
      approvedAtMillis: Date.now(),
    })
  );
  // Client writes to immutable attempts logs are strictly denied (server-only Admin SDK)
  await assertFails(
    ownerRainbow
      .collection("automation_executions")
      .doc("aex_p5_sens")
      .collection("attempts")
      .doc("att_client_spoof")
      .set({
        tenantId: TENANT_RAINBOW,
        executionId: "aex_p5_sens",
        idempotencyKey: "rule_p5_1__inv_1__2026-12-09",
        attemptNumber: 1,
        claimToken: "clm_owner_1",
        workerId: "Rainbow Owner",
        outcomeStatus: "SUCCEEDED",
        startedAtMillis: Date.now(),
      })
  );
  // Seed a server-written attempt via rules-disabled admin context and verify read/immutability/isolation
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("tenants")
      .doc(TENANT_RAINBOW)
      .collection("automation_executions")
      .doc("aex_p5_sens")
      .collection("attempts")
      .doc("att_1")
      .set({
        tenantId: TENANT_RAINBOW,
        executionId: "aex_p5_sens",
        idempotencyKey: "rule_p5_1__inv_1__2026-12-09",
        attemptNumber: 1,
        claimToken: "clm_cloud_1",
        workerId: "CloudFunction",
        outcomeStatus: "SUCCEEDED",
        startedAtMillis: Date.now(),
      });
  });
  await assertSucceeds(
    ownerRainbow
      .collection("automation_executions")
      .doc("aex_p5_sens")
      .collection("attempts")
      .doc("att_1")
      .get()
  );
  // Attempt records are immutable from clients (no update/delete) and isolated from rival tenant
  await assertFails(
    ownerRainbow
      .collection("automation_executions")
      .doc("aex_p5_sens")
      .collection("attempts")
      .doc("att_1")
      .update({ outcomeStatus: "FAILED" })
  );
  await assertFails(
    rivalOnRainbow
      .collection("automation_executions")
      .doc("aex_p5_sens")
      .collection("attempts")
      .doc("att_1")
      .get()
  );

  // 4. AI Gateway Policy & Usage: only owner can edit policy; tech can update usage; rival denied both
  await assertSucceeds(
    ownerRainbow.collection("settings").doc("ai_gateway").set({
      tenantId: TENANT_RAINBOW,
      dailyCallLimit: 150,
      monthlySpendLimitUsd: 25.0,
      redactCustomerPii: true,
    })
  );
  await assertFails(
    techRainbow.collection("settings").doc("ai_gateway").set({
      tenantId: TENANT_RAINBOW,
      dailyCallLimit: 5000,
    })
  );
  await assertSucceeds(
    techRainbow.collection("settings").doc("ai_gateway_usage").set({
      tenantId: TENANT_RAINBOW,
      dayKey: "2026-12-09",
      monthKey: "2026-12",
      todayCalls: 12,
      monthCalls: 44,
      monthSpendUsd: 0.42,
      lastUpdatedMillis: Date.now(),
    })
  );
  await assertFails(rivalOnRainbow.collection("settings").doc("ai_gateway").get());
  await assertFails(rivalOnRainbow.collection("settings").doc("ai_gateway_usage").get());
});

test("Phase 4 Cloud Independence: portal_tokens strictly server-only; cloud_backups, notification_audit, portal_approvals, and cloud_telemetry are Admin read-only", async () => {
  await seedMultiTenantFixtures();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const base = db.collection("tenants").doc(TENANT_RAINBOW);
    await base.collection("portal_tokens").doc("sha256_hash_abc").set({
      tokenHash: "sha256_hash_abc",
      tenantId: TENANT_RAINBOW,
      customerId: "cust_hoa_1",
      revoked: false,
    });
    await base.collection("cloud_backups").doc("cbk_2026_12_10").set({
      id: "cbk_2026_12_10",
      tenantId: TENANT_RAINBOW,
      status: "VERIFIED",
    });
    await base.collection("notification_audit").doc("ntf_1").set({
      id: "ntf_1",
      tenantId: TENANT_RAINBOW,
      channel: "SMS",
      deliveryStatus: "DELIVERED_CLOUD_SMS",
    });
    await base.collection("portal_approvals").doc("apr_1").set({
      tenantId: TENANT_RAINBOW,
      workOrderId: "wo_1",
      customerId: "cust_hoa_1",
      signerName: "Bayshore Manager",
    });
    await base.collection("settings").doc("cloud_telemetry").set({
      lastCloudBackupAtMillis: Date.now(),
    });
  });

  const ownerRainbow = testEnv.authenticatedContext(RAINBOW_OWNER_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const techRainbow = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const rivalOnRainbow = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);

  // portal_tokens MUST NEVER be readable or writable by ANY client (even owner)
  await assertFails(ownerRainbow.collection("portal_tokens").doc("sha256_hash_abc").get());
  await assertFails(ownerRainbow.collection("portal_tokens").doc("sha256_fake").set({ tokenHash: "sha256_fake" }));
  await assertFails(techRainbow.collection("portal_tokens").doc("sha256_hash_abc").get());

  // cloud_backups, notification_audit, portal_approvals, cloud_telemetry: Owner CAN read, NOBODY can write from client
  await assertSucceeds(ownerRainbow.collection("cloud_backups").doc("cbk_2026_12_10").get());
  await assertSucceeds(ownerRainbow.collection("notification_audit").doc("ntf_1").get());
  await assertSucceeds(ownerRainbow.collection("portal_approvals").doc("apr_1").get());
  await assertSucceeds(ownerRainbow.collection("settings").doc("cloud_telemetry").get());

  await assertFails(ownerRainbow.collection("cloud_backups").doc("cbk_spoof").set({ status: "VERIFIED" }));
  await assertFails(ownerRainbow.collection("notification_audit").doc("ntf_spoof").set({ channel: "SMS" }));
  await assertFails(ownerRainbow.collection("portal_approvals").doc("apr_spoof").set({ signerName: "Fake" }));
  await assertFails(ownerRainbow.collection("settings").doc("cloud_telemetry").set({ lastCloudBackupAtMillis: 1 }));

  // Field tech and rival tenant denied reading server audit/backup collections
  await assertFails(techRainbow.collection("cloud_backups").doc("cbk_2026_12_10").get());
  await assertFails(techRainbow.collection("settings").doc("cloud_telemetry").get());
  await assertFails(rivalOnRainbow.collection("cloud_backups").doc("cbk_2026_12_10").get());
  await assertFails(rivalOnRainbow.collection("portal_approvals").doc("apr_1").get());

  // feature_flags: Owner can write, tech can read but not write, rival denied
  await assertSucceeds(ownerRainbow.collection("settings").doc("feature_flags").set({ releaseChannel: "PRODUCTION" }));
  await assertSucceeds(techRainbow.collection("settings").doc("feature_flags").get());
  await assertFails(techRainbow.collection("settings").doc("feature_flags").set({ releaseChannel: "BETA" }));
  await assertFails(rivalOnRainbow.collection("settings").doc("feature_flags").get());
});

test("Email Outbox Relay: owner can create PENDING job, query PENDING, and transition to PROCESSING/SENT; cross-user, unauth, secret fields, and immutable mutations denied", async () => {
  const ts = new Date(Date.now() - 1000);
  const validJob = {
    userId: ALICE_UID,
    toEmail: "customer@example.com",
    subject: "Invoice INV-454297 — Rainbow Pools Unlimited LLC",
    htmlBody: "<html><body><h1>Branded Invoice</h1></body></html>",
    plainText: "Branded Invoice",
    category: "invoice",
    relatedId: "inv_454297",
    status: "PENDING",
    source: "netlify",
    createdAtMillis: Date.now() - 1000,
    createdAt: ts,
    updatedAt: ts,
  };

  // Unauthenticated denied
  const unauthCol = testEnv.unauthenticatedContext().firestore().collection("users").doc(ALICE_UID).collection("email_outbox");
  await assertFails(unauthCol.doc("job_unauth").set(validJob));
  await assertFails(unauthCol.get());

  // Owner create, filtered query (matches Kotlin relay), and status transition succeed
  const aliceCol = testEnv.authenticatedContext(ALICE_UID).firestore().collection("users").doc(ALICE_UID).collection("email_outbox");
  await assertSucceeds(aliceCol.doc("job_1").set(validJob));
  await assertSucceeds(aliceCol.where("status", "==", "PENDING").get());
  await assertSucceeds(aliceCol.doc("job_1").update({
    status: "PROCESSING",
    processedByDevice: "Pixel-9",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertSucceeds(aliceCol.doc("job_1").update({
    status: "SENT",
    senderEmail: "robert.offenbacker@gmail.com",
    deliveredRecipient: "customer@example.com",
    sentAtMillis: Date.now(),
    updatedAt: new Date(Date.now() - 200),
  }));

  // Cross-user isolation: Bob cannot read, create, update, or delete Alice's outbox
  const bobAliceCol = testEnv.authenticatedContext(BOB_UID).firestore().collection("users").doc(ALICE_UID).collection("email_outbox");
  await assertFails(bobAliceCol.get());
  await assertFails(bobAliceCol.doc("job_1").get());
  await assertFails(bobAliceCol.doc("job_1").update({ status: "FAILED", updatedAt: new Date(Date.now() - 100) }));
  await assertFails(bobAliceCol.doc("job_1").delete());

  // Reject secret fields, spoofed initial status, tampered future timestamps, and immutable createdAt mutation
  await assertFails(aliceCol.doc("job_secret").set({ ...validJob, appPassword: "leaked" }));
  await assertFails(aliceCol.doc("job_sent_init").set({ ...validJob, status: "SENT" }));
  await assertFails(aliceCol.doc("job_future").set({ ...validJob, createdAt: new Date(Date.now() + 60000) }));
  await assertFails(aliceCol.doc("job_1").update({ createdAt: new Date(Date.now() - 100), updatedAt: new Date(Date.now() - 100) }));
  await assertFails(aliceCol.doc("job_1").update({ htmlBody: "<script>tamper</script>", updatedAt: new Date(Date.now() - 100) }));
  await assertSucceeds(aliceCol.doc("job_1").delete());
});

test("Training Academy & Safety Acknowledgments: server-only writes for progress/attempts/safety_acknowledgments, active technician read-own isolation, admin read, and suspended/rival/unauth denial", async () => {
  await seedMultiTenantFixtures();
  const OTHER_TECH_UID = "rainbow_other_tech_uid";
  const SUSPENDED_TECH_UID = "rainbow_suspended_tech_uid";

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const base = db.collection("tenants").doc(TENANT_RAINBOW);

    await base.collection("members").doc(OTHER_TECH_UID).set({
      tenantId: TENANT_RAINBOW,
      userId: OTHER_TECH_UID,
      role: "FIELD_TECHNICIAN",
      status: "ACTIVE",
    });
    await base.collection("members").doc(SUSPENDED_TECH_UID).set({
      tenantId: TENANT_RAINBOW,
      userId: SUSPENDED_TECH_UID,
      role: "FIELD_TECHNICIAN",
      status: "SUSPENDED",
    });

    await base.collection("academy_progress").doc("prog_tech1_lsi").set({
      progressId: "prog_tech1_lsi",
      tenantId: TENANT_RAINBOW,
      technicianId: RAINBOW_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      bestQuizScorePercent: 100,
      passed: true,
      syncStatus: "CONFIRMED_FIREBASE",
    });
    await base.collection("academy_progress").doc("prog_tech2_lsi").set({
      progressId: "prog_tech2_lsi",
      tenantId: TENANT_RAINBOW,
      technicianId: OTHER_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      bestQuizScorePercent: 80,
      passed: true,
      syncStatus: "CONFIRMED_FIREBASE",
    });
    await base.collection("academy_progress").doc("prog_suspended_lsi").set({
      progressId: "prog_suspended_lsi",
      tenantId: TENANT_RAINBOW,
      technicianId: SUSPENDED_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      bestQuizScorePercent: 100,
      passed: true,
      syncStatus: "CONFIRMED_FIREBASE",
    });

    await base.collection("academy_attempts").doc("att_tech1_1").set({
      attemptId: "att_tech1_1",
      tenantId: TENANT_RAINBOW,
      technicianId: RAINBOW_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      scorePercent: 100,
      passed: true,
    });
    await base.collection("academy_attempts").doc("att_tech2_1").set({
      attemptId: "att_tech2_1",
      tenantId: TENANT_RAINBOW,
      technicianId: OTHER_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      scorePercent: 80,
      passed: true,
    });
    await base.collection("academy_attempts").doc("att_suspended_1").set({
      attemptId: "att_suspended_1",
      tenantId: TENANT_RAINBOW,
      technicianId: SUSPENDED_TECH_UID,
      moduleId: "mod_water_chem_lsi",
      scorePercent: 100,
      passed: true,
    });

    await base.collection("safety_acknowledgments").doc("sack_tech1_acid").set({
      ackId: "sack_tech1_acid",
      tenantId: TENANT_RAINBOW,
      technicianId: RAINBOW_TECH_UID,
      procedureId: "safe_muriatic_acid",
      curriculumVersion: "v2.0",
      acknowledgedAtMillis: Date.now() - 2000,
      acknowledgedAt: new Date(Date.now() - 2000),
      syncStatus: "CONFIRMED_FIREBASE",
    });
    await base.collection("safety_acknowledgments").doc("sack_tech2_acid").set({
      ackId: "sack_tech2_acid",
      tenantId: TENANT_RAINBOW,
      technicianId: OTHER_TECH_UID,
      procedureId: "safe_muriatic_acid",
      curriculumVersion: "v2.0",
      acknowledgedAtMillis: Date.now() - 2000,
      acknowledgedAt: new Date(Date.now() - 2000),
      syncStatus: "CONFIRMED_FIREBASE",
    });
    await base.collection("safety_acknowledgments").doc("sack_suspended_acid").set({
      ackId: "sack_suspended_acid",
      tenantId: TENANT_RAINBOW,
      technicianId: SUSPENDED_TECH_UID,
      procedureId: "safe_muriatic_acid",
      curriculumVersion: "v2.0",
      acknowledgedAtMillis: Date.now() - 2000,
      acknowledgedAt: new Date(Date.now() - 2000),
      syncStatus: "CONFIRMED_FIREBASE",
    });
  });

  const ownerRainbow = testEnv.authenticatedContext(RAINBOW_OWNER_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const techRainbow = testEnv.authenticatedContext(RAINBOW_TECH_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const suspendedRainbow = testEnv.authenticatedContext(SUSPENDED_TECH_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const rivalRainbow = testEnv.authenticatedContext(SUNCOAST_OWNER_UID).firestore().collection("tenants").doc(TENANT_RAINBOW);
  const unauthRainbow = testEnv.unauthenticatedContext().firestore().collection("tenants").doc(TENANT_RAINBOW);

  // 1. Admin reads all tenant Academy records; active Tech reads ONLY own records
  await assertSucceeds(ownerRainbow.collection("academy_progress").get());
  await assertSucceeds(ownerRainbow.collection("academy_attempts").get());
  await assertSucceeds(ownerRainbow.collection("safety_acknowledgments").get());

  await assertSucceeds(techRainbow.collection("academy_progress").where("technicianId", "==", RAINBOW_TECH_UID).get());
  await assertSucceeds(techRainbow.collection("academy_progress").doc("prog_tech1_lsi").get());
  await assertSucceeds(techRainbow.collection("academy_attempts").where("technicianId", "==", RAINBOW_TECH_UID).get());
  await assertSucceeds(techRainbow.collection("academy_attempts").doc("att_tech1_1").get());
  await assertSucceeds(techRainbow.collection("safety_acknowledgments").where("technicianId", "==", RAINBOW_TECH_UID).get());
  await assertSucceeds(techRainbow.collection("safety_acknowledgments").doc("sack_tech1_acid").get());

  // 2. Tech CANNOT list unfiltered collections or read another tech's docs
  await assertFails(techRainbow.collection("academy_progress").get());
  await assertFails(techRainbow.collection("academy_progress").doc("prog_tech2_lsi").get());
  await assertFails(techRainbow.collection("academy_attempts").get());
  await assertFails(techRainbow.collection("academy_attempts").doc("att_tech2_1").get());
  await assertFails(techRainbow.collection("safety_acknowledgments").get());
  await assertFails(techRainbow.collection("safety_acknowledgments").doc("sack_tech2_acid").get());

  // 3. Suspended member CANNOT read even their own Academy or safety acknowledgment records
  await assertFails(suspendedRainbow.collection("academy_progress").doc("prog_suspended_lsi").get());
  await assertFails(suspendedRainbow.collection("academy_progress").where("technicianId", "==", SUSPENDED_TECH_UID).get());
  await assertFails(suspendedRainbow.collection("academy_attempts").doc("att_suspended_1").get());
  await assertFails(suspendedRainbow.collection("safety_acknowledgments").doc("sack_suspended_acid").get());
  await assertFails(suspendedRainbow.collection("safety_acknowledgments").where("technicianId", "==", SUSPENDED_TECH_UID).get());

  // 4. Rival tenant & unauthenticated users CANNOT read any Academy or safety acknowledgment records
  await assertFails(rivalRainbow.collection("academy_progress").get());
  await assertFails(rivalRainbow.collection("academy_attempts").get());
  await assertFails(rivalRainbow.collection("safety_acknowledgments").get());
  await assertFails(unauthRainbow.collection("academy_progress").doc("prog_tech1_lsi").get());
  await assertFails(unauthRainbow.collection("safety_acknowledgments").doc("sack_tech1_acid").get());

  // 5. ALL direct client writes (create, update, delete) MUST FAIL on academy_progress, academy_attempts, and safety_acknowledgments — even for Owner/Admin!
  const nowTs = new Date(Date.now() - 1000);
  await assertFails(ownerRainbow.collection("academy_progress").doc("prog_forged").set({
    progressId: "prog_forged",
    tenantId: TENANT_RAINBOW,
    technicianId: RAINBOW_TECH_UID,
    passed: true,
  }));
  await assertFails(techRainbow.collection("academy_progress").doc("prog_tech1_lsi").update({ bestQuizScorePercent: 100 }));
  await assertFails(ownerRainbow.collection("academy_progress").doc("prog_tech1_lsi").delete());

  await assertFails(ownerRainbow.collection("academy_attempts").doc("att_forged").set({
    attemptId: "att_forged",
    tenantId: TENANT_RAINBOW,
    technicianId: RAINBOW_TECH_UID,
    scorePercent: 100,
  }));
  await assertFails(techRainbow.collection("academy_attempts").doc("att_tech1_1").update({ scorePercent: 100 }));
  await assertFails(ownerRainbow.collection("academy_attempts").doc("att_tech1_1").delete());

  // Safety acknowledgments MUST ALSO be Cloud Functions (Admin SDK) only — no direct client create/update/delete
  await assertFails(techRainbow.collection("safety_acknowledgments").doc("sack_client_create").set({
    tenantId: TENANT_RAINBOW,
    technicianId: RAINBOW_TECH_UID,
    procedureId: "safe_muriatic_acid",
    acknowledgedAt: nowTs,
  }));
  await assertFails(ownerRainbow.collection("safety_acknowledgments").doc("sack_owner_create").set({
    tenantId: TENANT_RAINBOW,
    technicianId: RAINBOW_OWNER_UID,
    procedureId: "safe_muriatic_acid",
    acknowledgedAt: nowTs,
  }));
  await assertFails(techRainbow.collection("safety_acknowledgments").doc("sack_tech1_acid").update({ procedureId: "safe_truck_dot" }));
  await assertFails(ownerRainbow.collection("safety_acknowledgments").doc("sack_tech1_acid").delete());
  await assertFails(suspendedRainbow.collection("safety_acknowledgments").doc("sack_susp_create").set({
    tenantId: TENANT_RAINBOW,
    technicianId: SUSPENDED_TECH_UID,
    procedureId: "safe_muriatic_acid",
    acknowledgedAt: nowTs,
  }));
  await assertFails(rivalRainbow.collection("safety_acknowledgments").doc("sack_rival_create").set({
    tenantId: TENANT_RAINBOW,
    technicianId: SUNCOAST_OWNER_UID,
    procedureId: "safe_muriatic_acid",
    acknowledgedAt: nowTs,
  }));
  await assertFails(unauthRainbow.collection("safety_acknowledgments").doc("sack_unauth_create").set({
    tenantId: TENANT_RAINBOW,
    technicianId: RAINBOW_TECH_UID,
    procedureId: "safe_muriatic_acid",
    acknowledgedAt: nowTs,
  }));
});


