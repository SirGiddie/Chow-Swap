const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_1";
const BOB_UID = "bob_trader_2";
const CHARLIE_UID = "charlie_outsider_3";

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

test("Unauthenticated user cannot read or write users, offers, or exchanges", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("offers").where("status", "==", "OPEN").get());
  await assertFails(unauthDb.collection("users").where("sharingLocation", "==", true).get());
  await assertFails(unauthDb.collection("exchanges").get());
  await assertFails(
    unauthDb.collection("offers").doc("offer_1").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Sourdough",
      description: "Fresh baked",
      category: "BAKERY",
      offeringItem: "Bread",
      seekingItem: "Honey",
      quantityLabel: "2 loaves",
      latitude: 37.77,
      longitude: -122.41,
      status: "OPEN",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User presence: owner can create/update own presence, query sharing users, and cannot spoof another user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      latitude: 37.7749,
      longitude: -122.4194,
      sharingLocation: true,
      alertRadiusKm: 5.0,
      alertsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update preserving createdAt succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      latitude: 37.7755,
      longitude: -122.4188,
      sharingLocation: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob queries sharing users (matches BarterRepository.observeNearbySharingUsers)
  await assertSucceeds(
    bobDb.collection("users").where("sharingLocation", "==", true).get()
  );

  // Unfiltered list on users must fail
  await assertFails(bobDb.collection("users").get());

  // Bob cannot modify Alice's presence
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      sharingLocation: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Offers: Kotlin create, filtered list queries, reserve, release, and security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Valid create (no @DocumentId `id` key, no `reservedByUid`)
  await assertSucceeds(
    aliceDb.collection("offers").doc("offer_bread").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Fresh Sourdough Loaves",
      description: "Baked this morning, crisp crust.",
      category: "BAKERY",
      offeringItem: "Sourdough",
      seekingItem: "Local Honey",
      quantityLabel: "2 loaves",
      latitude: 37.7749,
      longitude: -122.4194,
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost `id` field or future timestamp
  await assertFails(
    aliceDb.collection("offers").doc("offer_bad_id").set({
      id: "offer_bad_id",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Apples",
      description: "Organic",
      category: "PRODUCE",
      offeringItem: "Apples",
      seekingItem: "Oats",
      quantityLabel: "1 kg",
      latitude: 37.77,
      longitude: -122.41,
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("offers").doc("offer_future").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Apples",
      description: "Organic",
      category: "PRODUCE",
      offeringItem: "Apples",
      seekingItem: "Oats",
      quantityLabel: "1 kg",
      latitude: 37.77,
      longitude: -122.41,
      status: "OPEN",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );

  // Matching repository queries succeed; unfiltered list fails
  await assertSucceeds(bobDb.collection("offers").where("status", "==", "OPEN").get());
  await assertSucceeds(aliceDb.collection("offers").where("ownerId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("offers").get());

  // Bob reserves the OPEN offer
  await assertSucceeds(
    bobDb.collection("offers").doc("offer_bread").update({
      status: "RESERVED",
      reservedByUid: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Charlie cannot hijack Bob's reserved offer
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(
    charlieDb.collection("offers").doc("offer_bread").update({
      status: "RESERVED",
      reservedByUid: CHARLIE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice completes the offer; subsequent updates are locked (terminal state)
  await assertSucceeds(
    aliceDb.collection("offers").doc("offer_bread").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("offers").doc("offer_bread").update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Exchanges & Chat Messages: 1:1 participant isolation and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("offers").doc("offer_honey").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Wildflower Honey",
      description: "Raw local jars",
      category: "BEVERAGES",
      offeringItem: "Honey",
      seekingItem: "Tomatoes",
      quantityLabel: "2 jars",
      latitude: 37.775,
      longitude: -122.418,
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  const exchangeId = `offer_honey_${BOB_UID}`;
  const participants = [ALICE_UID, BOB_UID];

  await assertSucceeds(
    bobDb.collection("exchanges").doc(exchangeId).set({
      offerId: "offer_honey",
      offerTitle: "Wildflower Honey",
      ownerId: ALICE_UID,
      ownerName: "Alice",
      requesterId: BOB_UID,
      requesterName: "Bob",
      participantUids: participants,
      status: "ACTIVE",
      lastMessageText: "Hi Alice! Let's trade for tomatoes.",
      lastMessageSenderId: BOB_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Send message inside exchange
  await assertSucceeds(
    bobDb.collection("exchanges").doc(exchangeId).collection("messages").doc("msg_1").set({
      exchangeId,
      senderId: BOB_UID,
      senderName: "Bob",
      participantUids: participants,
      text: "Meet at Elm Park bench at 5 PM?",
      messageType: "MEETUP_PIN",
      meetupLat: 37.7751,
      meetupLng: -122.4185,
      createdAt: new Date(Date.now() - 2000),
    })
  );

  // Alice queries her exchanges and messages cleanly
  await assertSucceeds(
    aliceDb.collection("exchanges").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb
      .collection("exchanges")
      .doc(exchangeId)
      .collection("messages")
      .where("participantUids", "array-contains", ALICE_UID)
      .get()
  );

  // Charlie (non-participant) is denied read & write on exchange & messages
  await assertFails(charlieDb.collection("exchanges").doc(exchangeId).get());
  await assertFails(
    charlieDb.collection("exchanges").doc(exchangeId).collection("messages").doc("msg_1").get()
  );
  await assertFails(
    charlieDb.collection("exchanges").doc(exchangeId).collection("messages").get()
  );
  await assertFails(
    charlieDb
      .collection("exchanges")
      .doc(exchangeId)
      .collection("messages")
      .where("participantUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("exchanges").doc(exchangeId).collection("messages").doc("msg_hack").set({
      exchangeId,
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      participantUids: participants,
      text: "Spoofed message",
      messageType: "TEXT",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable
  await assertFails(
    bobDb.collection("exchanges").doc(exchangeId).collection("messages").doc("msg_1").update({
      text: "Edited",
    })
  );
});

test("User Alerts subcollection: strict owner-only access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_offer_1").set({
      offerId: "offer_1",
      offerTitle: "Heirloom Tomatoes",
      ownerName: "Bob",
      distanceKm: 1.4,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("alerts").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alerts").get());
});
