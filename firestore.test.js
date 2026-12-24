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

function sampleBillPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    billRegisterDate: "17.12.26",
    billNo: "W-1613/26",
    supplierName: "Aung Myin Pyae Sone",
    contractNo: "MBCCD/WC-371/2026",
    contractDate: "22 Oct 2026",
    projectName: "AUD Project, Grand Avenue Road (GR-P01 to 10) Right Side",
    letterRefNo: "AMPS/စီမံ/ဒီဇင်ဘာလ/၂၀၂၆ (၁၆၃)",
    letterDate: "16 Dec 2026",
    requestedTermNos: "No. 3, 11, 12",
    shortDescription:
      "Hardcore & Crushed Rock Laying (80%) 6% + Panel-07 & 08 Concrete Casting & Joint Sealant 12%",
    claimPercentage: "18%",
    claimAmount: 22770000,
    totalContractAmount: 126500000,
    remark: "Bill - CPO ထုတ်ရန်",
    status: "PENDING",
    pdfFileName: "Grand_AvenueRoad_P07to08.pdf",
    pdfLocalPath: "bill_sample_1.pdf",
    pdfPageCount: 28,
    pdfSizeBytes: 12582912,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function sampleContractPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    contractNo: "MBCCD/WC-371/2026",
    title: "Grand Avenue Road Concrete Pavement (GR-P01 to 10)",
    vendorName: "Aung Myin Pyae Sone",
    projectName: "AUD Project, WCR to Myo Pat Lann",
    contractDate: "22 Oct 2026",
    originalValue: 126500000,
    approvedChangeOrderTotal: 0,
    expectedTotalTerms: 12,
    status: "ACTIVE",
    notes: "Original signed BOQ scope",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function sampleChangeOrderPayload(uid, contractId, overrides = {}) {
  const now = new Date(Date.now() - 4000);
  return {
    userId: uid,
    contractId,
    changeOrderNo: "CO-01",
    description: "Additional drainage culvert extension near Panel-08",
    amount: 14500000,
    effectiveDate: "12 Dec 2026",
    status: "APPROVED",
    remark: "Approved by Chief Engineer",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read, list, or write bills", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bills").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("bills")
      .doc("bill_1")
      .set(sampleBillPayload(ALICE_UID))
  );
});

test("Owner can create, read, list, partially update, and delete bills", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const billsRef = aliceDb.collection("users").doc(ALICE_UID).collection("bills");

  await assertSucceeds(billsRef.get());
  await assertSucceeds(billsRef.doc("bill_1").set(sampleBillPayload(ALICE_UID)));
  await assertSucceeds(billsRef.doc("bill_1").get());
  await assertSucceeds(billsRef.orderBy("createdAt", "desc").get());

  await assertSucceeds(
    billsRef.doc("bill_1").update({
      status: "CPO_READY",
      remark: "CPO approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    billsRef.doc("bill_1").update({
      pdfFileName: "Updated_Bill.pdf",
      pdfLocalPath: "updated_123.pdf",
      pdfPageCount: 12,
      pdfSizeBytes: 2048000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(billsRef.doc("bill_1").delete());
});

test("Rejects invalid status, ghost keys, @DocumentId id key, and immutable mutations on bills", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const billsRef = aliceDb.collection("users").doc(ALICE_UID).collection("bills");

  await assertFails(
    billsRef.doc("bad_id_field").set(sampleBillPayload(ALICE_UID, { id: "bad_id_field" }))
  );
  await assertFails(
    billsRef.doc("bad_ghost").set(sampleBillPayload(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    billsRef.doc("bad_status").set(sampleBillPayload(ALICE_UID, { status: "UNKNOWN" }))
  );
  await assertFails(
    billsRef.doc("bad_future_ts").set(
      sampleBillPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );
  await assertFails(
    billsRef.doc("bad_negative_amt").set(sampleBillPayload(ALICE_UID, { claimAmount: -500 }))
  );

  await assertSucceeds(billsRef.doc("bill_guard").set(sampleBillPayload(ALICE_UID)));
  await assertFails(
    billsRef.doc("bill_guard").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    billsRef.doc("bill_guard").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    billsRef.doc("bill_guard").update({
      billNo: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user access is strictly denied on bills", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("bills")
      .doc("bob_bill")
      .set(sampleBillPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobBills = aliceDb.collection("users").doc(BOB_UID).collection("bills");
  await assertFails(bobBills.doc("bob_bill").get());
  await assertFails(bobBills.get());
  await assertFails(
    bobBills.doc("bob_bill").update({
      status: "PAID",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobBills.doc("bob_bill").delete());
});

test("Owner can CRUD contracts and additive/deductive change orders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const contractsRef = aliceDb.collection("users").doc(ALICE_UID).collection("contracts");

  await assertSucceeds(contractsRef.get());
  await assertSucceeds(
    contractsRef.doc("ctr_1").set(sampleContractPayload(ALICE_UID))
  );
  await assertSucceeds(contractsRef.doc("ctr_1").get());
  await assertSucceeds(contractsRef.orderBy("createdAt", "desc").get());

  // Partial update on contract
  await assertSucceeds(
    contractsRef.doc("ctr_1").update({
      status: "ON_HOLD",
      approvedChangeOrderTotal: 14500000,
      expectedTotalTerms: 15,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Negative net change order total allowed for deductive variations
  await assertSucceeds(
    contractsRef.doc("ctr_1").update({
      approvedChangeOrderTotal: -2500000,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Change orders subcollection
  const coRef = contractsRef.doc("ctr_1").collection("changeOrders");
  await assertSucceeds(coRef.get());
  await assertSucceeds(
    coRef.doc("co_1").set(sampleChangeOrderPayload(ALICE_UID, "ctr_1"))
  );
  await assertSucceeds(
    coRef.doc("co_2").set(
      sampleChangeOrderPayload(ALICE_UID, "ctr_1", {
        changeOrderNo: "CO-02",
        description: "Omitted curbstone scope deduction",
        amount: -3200000,
        status: "PROPOSED",
      })
    )
  );
  await assertSucceeds(coRef.orderBy("createdAt", "desc").get());

  // Partial update on change order status
  await assertSucceeds(
    coRef.doc("co_2").update({
      status: "APPROVED",
      remark: "Signed deduction",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(coRef.doc("co_1").delete());
  await assertSucceeds(contractsRef.doc("ctr_1").delete());
});

test("Rejects invalid contract and change order payloads and cross-user access", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("contracts").get()
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const contractsRef = aliceDb.collection("users").doc(ALICE_UID).collection("contracts");

  await assertFails(
    contractsRef.doc("bad_id").set(sampleContractPayload(ALICE_UID, { id: "bad_id" }))
  );
  await assertFails(
    contractsRef.doc("bad_ghost").set(sampleContractPayload(ALICE_UID, { isVerified: true }))
  );
  await assertFails(
    contractsRef.doc("bad_status").set(sampleContractPayload(ALICE_UID, { status: "DRAFT" }))
  );
  await assertFails(
    contractsRef.doc("bad_orig").set(sampleContractPayload(ALICE_UID, { originalValue: -100 }))
  );
  await assertFails(
    contractsRef.doc("bad_terms").set(sampleContractPayload(ALICE_UID, { expectedTotalTerms: 0 }))
  );

  await assertSucceeds(contractsRef.doc("ctr_guard").set(sampleContractPayload(ALICE_UID)));
  const coRef = contractsRef.doc("ctr_guard").collection("changeOrders");

  await assertFails(
    coRef.doc("bad_parent").set(sampleChangeOrderPayload(ALICE_UID, "wrong_parent"))
  );
  await assertFails(
    coRef.doc("bad_status").set(sampleChangeOrderPayload(ALICE_UID, "ctr_guard", { status: "PAID" }))
  );
  await assertFails(
    coRef.doc("bad_ghost").set(sampleChangeOrderPayload(ALICE_UID, "ctr_guard", { extraField: "x" }))
  );
  await assertFails(
    coRef.doc("bad_future").set(
      sampleChangeOrderPayload(ALICE_UID, "ctr_guard", { createdAt: new Date(Date.now() + 60000) })
    )
  );

  await assertSucceeds(coRef.doc("co_guard").set(sampleChangeOrderPayload(ALICE_UID, "ctr_guard")));
  await assertFails(
    coRef.doc("co_guard").update({
      contractId: "other_contract",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    coRef.doc("co_guard").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation on contracts and change orders
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("contracts").doc("bob_ctr").set(
      sampleContractPayload(BOB_UID)
    );
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("contracts")
      .doc("bob_ctr")
      .collection("changeOrders")
      .doc("bob_co")
      .set(sampleChangeOrderPayload(BOB_UID, "bob_ctr"));
  });

  const bobContracts = aliceDb.collection("users").doc(BOB_UID).collection("contracts");
  await assertFails(bobContracts.get());
  await assertFails(bobContracts.doc("bob_ctr").get());
  await assertFails(bobContracts.doc("bob_ctr").collection("changeOrders").get());
  await assertFails(bobContracts.doc("bob_ctr").collection("changeOrders").doc("bob_co").delete());
});
