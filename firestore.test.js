const { test, describe, before, after, beforeEach } = require("node:test");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require("@firebase/rules-unit-testing");
const {
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  orderBy,
  serverTimestamp,
  Timestamp
} = require("firebase/firestore");
const fs = require("node:fs");
const path = require("node:path");

const PROJECT_ID = "gen-lang-client-0351189869";
const DATABASE_ID = "ai-studio-android-saldo-726827e6-4604-45d3-bc76-4693b04a2a37";

let testEnv;

function dbFor(uid) {
  const ctx = uid ? testEnv.authenticatedContext(uid) : testEnv.unauthenticatedContext();
  return ctx.firestore(DATABASE_ID);
}

function validAccount(uid, overrides = {}) {
  return {
    userId: uid,
    name: "Efectivo",
    accountType: "CASH",
    initialBalance: 500.0,
    colorHex: 0xff059669,
    iconKey: "wallet",
    defaultAccount: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validCategory(uid, overrides = {}) {
  return {
    userId: uid,
    name: "Alimentación",
    colorHex: 0xff059669,
    iconKey: "restaurant",
    type: "EXPENSE",
    monthlyBudget: 1200.0,
    defaultCategory: true,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validTransaction(uid, overrides = {}) {
  return {
    userId: uid,
    title: "Supermercado",
    amount: 145.5,
    type: "EXPENSE",
    categoryId: "cat_food",
    accountId: "acc_cash",
    destinationAccountId: null,
    timestamp: 1732700000000,
    notes: "Compra semanal",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validLoan(uid, overrides = {}) {
  return {
    userId: uid,
    personName: "Ana López",
    direction: "GRANTED",
    principalAmount: 1000.0,
    paidAmount: 0.0,
    loanDate: 1732700000000,
    dueDate: null,
    notes: "Préstamo personal",
    settled: false,
    accountId: "acc_cash",
    incomeCategoryId: null,
    expenseCategoryId: "cat_loan_granted",
    transactionId: "tx_1",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validLoanPayment(uid, overrides = {}) {
  return {
    userId: uid,
    loanId: "loan_1",
    amount: 250.0,
    timestamp: 1732786400000,
    note: "Primer abono",
    accountId: "acc_cash",
    categoryId: "cat_loan_payment",
    transactionId: "tx_2",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

function validSettings(uid, overrides = {}) {
  return {
    userId: uid,
    currencySymbol: "$",
    themeMode: "SYSTEM",
    pcWebAppUrl: "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

describe("Nivia Firestore Security Rules", () => {
  before(async () => {
    const rules = fs.readFileSync(path.join(__dirname, "firestore.rules"), "utf8");
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: "127.0.0.1",
        port: 8085,
        rules
      }
    });
  });

  after(async () => {
    await testEnv.cleanup();
  });

  beforeEach(async () => {
    await testEnv.clearFirestore();
  });

  test("denies all unauthenticated reads and writes across collections", async () => {
    const anon = dbFor(null);
    await assertFails(getDoc(doc(anon, "users/alice_uid/accounts/acc_1")));
    await assertFails(getDocs(collection(anon, "users/alice_uid/transactions")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/accounts/acc_1"), validAccount("alice_uid")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/categories/cat_1"), validCategory("alice_uid")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/transactions/tx_1"), validTransaction("alice_uid")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/loans/loan_1"), validLoan("alice_uid")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/loan_payments/pay_1"), validLoanPayment("alice_uid")));
    await assertFails(setDoc(doc(anon, "users/alice_uid/settings/preferences"), validSettings("alice_uid")));
  });

  test("enforces strict cross-user isolation on reads, queries, writes, and deletes", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      const adminDb = ctx.firestore(DATABASE_ID);
      await setDoc(doc(adminDb, "users/alice_uid/accounts/acc_1"), {
        ...validAccount("alice_uid"),
        createdAt: Timestamp.now(),
        updatedAt: Timestamp.now()
      });
      await setDoc(doc(adminDb, "users/alice_uid/transactions/tx_1"), {
        ...validTransaction("alice_uid"),
        createdAt: Timestamp.now(),
        updatedAt: Timestamp.now()
      });
    });

    const bob = dbFor("bob_uid");
    await assertFails(getDoc(doc(bob, "users/alice_uid/accounts/acc_1")));
    await assertFails(getDocs(collection(bob, "users/alice_uid/transactions")));
    await assertFails(setDoc(doc(bob, "users/alice_uid/accounts/acc_2"), validAccount("bob_uid")));
    await assertFails(updateDoc(doc(bob, "users/alice_uid/accounts/acc_1"), { name: "Hacked", updatedAt: serverTimestamp() }));
    await assertFails(deleteDoc(doc(bob, "users/alice_uid/accounts/acc_1")));
  });

  test("accounts CRUD and field validation", async () => {
    const alice = dbFor("alice_uid");
    const accRef = doc(alice, "users/alice_uid/accounts/acc_cash");

    await assertSucceeds(setDoc(accRef, validAccount("alice_uid")));
    await assertSucceeds(getDoc(accRef));
    await assertSucceeds(updateDoc(accRef, { name: "Efectivo Principal", initialBalance: 850.0, updatedAt: serverTimestamp() }));

    // Reject forged userId, invalid accountType, empty name, bad doc id, immutable createdAt change
    await assertFails(setDoc(doc(alice, "users/alice_uid/accounts/acc_bad_uid"), validAccount("bob_uid")));
    await assertFails(setDoc(doc(alice, "users/alice_uid/accounts/acc_bad_type"), validAccount("alice_uid", { accountType: "CRYPTO" })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/accounts/acc_empty_name"), validAccount("alice_uid", { name: "" })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/accounts/bad.id"), validAccount("alice_uid")));
    await assertFails(updateDoc(accRef, { userId: "bob_uid", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(accRef, { createdAt: Timestamp.fromMillis(1000), updatedAt: serverTimestamp() }));

    await assertSucceeds(deleteDoc(accRef));
  });

  test("categories CRUD, budgets, and type validation", async () => {
    const alice = dbFor("alice_uid");
    const expCat = doc(alice, "users/alice_uid/categories/cat_food");
    const incCat = doc(alice, "users/alice_uid/categories/cat_loan_received");

    await assertSucceeds(setDoc(expCat, validCategory("alice_uid")));
    await assertSucceeds(setDoc(incCat, validCategory("alice_uid", {
      name: "Préstamo recibido",
      type: "INCOME",
      monthlyBudget: 0.0,
      iconKey: "loan_received"
    })));
    await assertSucceeds(updateDoc(expCat, { monthlyBudget: 1500.0, updatedAt: serverTimestamp() }));

    await assertFails(setDoc(doc(alice, "users/alice_uid/categories/cat_neg"), validCategory("alice_uid", { monthlyBudget: -10 })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/categories/cat_tr"), validCategory("alice_uid", { type: "TRANSFER" })));
  });

  test("transactions CRUD, transfers, queries, and validation", async () => {
    const alice = dbFor("alice_uid");
    const txRef = doc(alice, "users/alice_uid/transactions/tx_1");
    const transferRef = doc(alice, "users/alice_uid/transactions/tx_2");

    await assertSucceeds(setDoc(txRef, validTransaction("alice_uid")));
    await assertSucceeds(setDoc(transferRef, validTransaction("alice_uid", {
      title: "Transferencia",
      type: "TRANSFER",
      categoryId: null,
      accountId: "acc_bank",
      destinationAccountId: "acc_cash",
      timestamp: 1732700100000
    })));

    await assertSucceeds(getDocs(query(collection(alice, "users/alice_uid/transactions"), orderBy("timestamp", "desc"))));
    await assertSucceeds(updateDoc(txRef, { amount: 180.0, notes: "Editado", updatedAt: serverTimestamp() }));

    // Negative cases
    await assertFails(setDoc(doc(alice, "users/alice_uid/transactions/tx_zero"), validTransaction("alice_uid", { amount: 0 })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/transactions/tx_neg"), validTransaction("alice_uid", { amount: -50 })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/transactions/tx_empty"), validTransaction("alice_uid", { title: "" })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/transactions/tx_extra"), validTransaction("alice_uid", { hacked: true })));

    await assertSucceeds(deleteDoc(txRef));
  });

  test("loans and loan_payments CRUD and validation", async () => {
    const alice = dbFor("alice_uid");
    const loanRef = doc(alice, "users/alice_uid/loans/loan_1");
    const paymentRef = doc(alice, "users/alice_uid/loan_payments/pay_1");

    await assertSucceeds(setDoc(loanRef, validLoan("alice_uid")));
    await assertSucceeds(setDoc(paymentRef, validLoanPayment("alice_uid")));
    await assertSucceeds(updateDoc(loanRef, { paidAmount: 250.0, settled: false, updatedAt: serverTimestamp() }));
    await assertSucceeds(updateDoc(paymentRef, { amount: 300.0, updatedAt: serverTimestamp() }));

    await assertFails(setDoc(doc(alice, "users/alice_uid/loans/loan_bad"), validLoan("alice_uid", { principalAmount: 0 })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/loans/loan_bad2"), validLoan("alice_uid", { direction: "UNKNOWN" })));
    await assertFails(setDoc(doc(alice, "users/alice_uid/loan_payments/pay_bad"), validLoanPayment("alice_uid", { amount: 0 })));

    await assertSucceeds(deleteDoc(paymentRef));
    await assertSucceeds(deleteDoc(loanRef));
  });

  test("settings document CRUD and default deny on unknown paths", async () => {
    const alice = dbFor("alice_uid");
    const settingsRef = doc(alice, "users/alice_uid/settings/preferences");

    await assertSucceeds(setDoc(settingsRef, validSettings("alice_uid")));
    await assertSucceeds(updateDoc(settingsRef, { currencySymbol: "Bs.", themeMode: "DARK", updatedAt: serverTimestamp() }));
    await assertFails(updateDoc(settingsRef, { themeMode: "SEPIA", updatedAt: serverTimestamp() }));
    await assertFails(getDoc(doc(alice, "unknown/doc1")));
  });
});
