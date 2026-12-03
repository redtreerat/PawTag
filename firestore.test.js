const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validFursonaPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Ember",
    species: "Red Fox",
    pronouns: "he/they",
    tagline: "Always down for fursuit hugs!",
    bio: "Con regular and digital artist.",
    traits: ["Fursuiter", "Hugs OK"],
    telegramLink: "@emberfox",
    discordLink: "emberfox",
    accentColorKey: "coral",
    avatarUrl: "https://cdn.example.com/ember-avatar.png",
    refImageUrls: ["https://cdn.example.com/ember-ref.jpg"],
    active: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validTaggedPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    name: "Koda",
    species: "Arctic Wolf",
    pronouns: "she/her",
    tagline: "Boops welcome!",
    bio: "Met at dealer's den.",
    traits: ["Artist", "Boops Welcome"],
    telegramLink: "https://t.me/kodawolf",
    discordLink: "kodawolf",
    accentColorKey: "teal",
    avatarUrl: "https://cdn.example.com/koda-avatar.png",
    refImageUrls: ["https://cdn.example.com/koda-ref1.png"],
    meetNote: "",
    sourceMethod: "NFC_PHONE",
    favorite: false,
    tagCount: 1,
    firstTaggedAt: now,
    lastTaggedAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPublicBadgePayload(ownerUid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    ownerId: ownerUid,
    name: "Ember",
    species: "Red Fox",
    pronouns: "he/they",
    tagline: "Always down for fursuit hugs!",
    bio: "Con regular and digital artist.",
    traits: ["Fursuiter", "Hugs OK"],
    telegramLink: "@emberfox",
    discordLink: "emberfox",
    accentColorKey: "coral",
    avatarUrl: "https://cdn.example.com/ember-avatar.png",
    refImageUrls: ["https://cdn.example.com/ember-ref.jpg"],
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

// --- 1. UNAUTHENTICATED DENIAL ---
test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("fursonas").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("fursonas")
      .doc("sona-1")
      .set(validFursonaPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tagged").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tagged")
      .doc("tag-1")
      .set(validTaggedPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("public_badges").doc("sona-1").get());
  await assertFails(unauthDb.collection("public_badges").get());
});

// --- 2. USER FURSONAS: OWNER CRUD, PARTIAL UPDATES & BOUNDS ---
test("User fursonas: owner create, list, partial updates, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("fursonas")
    .doc("sona-1");

  await assertSucceeds(ref.set(validFursonaPayload(ALICE_UID)));
  await assertSucceeds(ref.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fursonas").get()
  );

  // Partial update: edit profile fields
  await assertSucceeds(
    ref.update({
      name: "Ember Nova",
      tagline: "See you at the dance comp!",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Partial update: toggle active flag only
  await assertSucceeds(
    ref.update({
      active: false,
      updatedAt: new Date(Date.now() - 250),
    })
  );

  await assertSucceeds(ref.delete());
});

test("User fursonas: rejects ghost fields, id injection, future timestamps, and immutable edits", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("fursonas");

  // Reject @DocumentId 'id' inside written data
  await assertFails(
    col.doc("sona-id-leak").set(validFursonaPayload(ALICE_UID, { id: "sona-id-leak" }))
  );

  // Reject ghost field (shadow update test)
  await assertFails(
    col.doc("sona-ghost").set(validFursonaPayload(ALICE_UID, { isVerified: true }))
  );

  // Reject future timestamp
  await assertFails(
    col
      .doc("sona-future")
      .set(validFursonaPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject oversized name
  await assertFails(
    col.doc("sona-long").set(validFursonaPayload(ALICE_UID, { name: "A".repeat(41) }))
  );

  // Create valid doc, then reject immutable createdAt / userId updates
  const validRef = col.doc("sona-valid");
  await assertSucceeds(validRef.set(validFursonaPayload(ALICE_UID)));

  await assertFails(
    validRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    validRef.update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

// --- 3. USER TAGGED COLLECTION: CRUD, RE-TAG, FAVORITE, NOTE & ISOLATION ---
test("Tagged collection: owner create, list, re-tag, favorite, note update, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("tagged");
  const ref = col.doc("friend-badge-99");

  await assertSucceeds(ref.set(validTaggedPayload(ALICE_UID)));
  await assertSucceeds(col.get());

  // Action: toggle favorite
  await assertSucceeds(
    ref.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action: update meeting note
  await assertSucceeds(
    ref.update({
      meetNote: "Met in the fursuit lounge at Anthrocon!",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Action: re-tag friend via NFC
  await assertSucceeds(
    ref.update({
      name: "Koda Updated",
      species: "Arctic Wolf",
      pronouns: "she/they",
      tagline: "Round 2 boop!",
      bio: "Updated bio",
      traits: ["Artist"],
      telegramLink: "https://t.me/kodawolf",
      discordLink: "kodawolf",
      accentColorKey: "arctic",
      sourceMethod: "NFC_TAG",
      tagCount: 2,
      lastTaggedAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Tagged collection: rejects invalid sourceMethod, cross-user access, and tagCount decrease", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceCol = aliceDb.collection("users").doc(ALICE_UID).collection("tagged");

  // Invalid sourceMethod enum
  await assertFails(
    aliceCol
      .doc("bad-source")
      .set(validTaggedPayload(ALICE_UID, { sourceMethod: "BLUETOOTH" }))
  );

  // Seed valid tagged doc for Alice
  const ref = aliceCol.doc("friend-1");
  await assertSucceeds(ref.set(validTaggedPayload(ALICE_UID, { tagCount: 3 })));

  // Reject decreasing tagCount on re-tag
  await assertFails(
    ref.update({
      tagCount: 2,
      lastTaggedAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Cross-user isolation: Bob cannot read, list, update, or delete Alice's tagged friends
  const bobViewOfAlice = bobDb.collection("users").doc(ALICE_UID).collection("tagged");
  await assertFails(bobViewOfAlice.get());
  await assertFails(bobViewOfAlice.doc("friend-1").get());
  await assertFails(
    bobViewOfAlice.doc("friend-1").update({
      meetNote: "Hijacked",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(bobViewOfAlice.doc("friend-1").delete());
});

// --- 4. PUBLIC BADGES: EXACT-ID NFC RESOLUTION + STRICT LIST & WRITE ISOLATION ---
test("Public badges: owner CRUD & filtered list succeed; friend can get by exact ID but cannot list or modify", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceBadgeRef = aliceDb.collection("public_badges").doc("badge-abc-123");
  await assertSucceeds(aliceBadgeRef.set(validPublicBadgePayload(ALICE_UID)));

  // Owner can list their own badges via filtered query
  await assertSucceeds(
    aliceDb.collection("public_badges").where("ownerId", "==", ALICE_UID).get()
  );

  // Unfiltered list on public_badges must be rejected (anti-scraping)
  await assertFails(aliceDb.collection("public_badges").get());
  await assertFails(bobDb.collection("public_badges").get());

  // Bob can resolve Alice's exact badge ID after tapping her NFC tag
  await assertSucceeds(bobDb.collection("public_badges").doc("badge-abc-123").get());

  // Bob CANNOT update or delete Alice's public badge or spoof ownerId
  await assertFails(
    bobDb.collection("public_badges").doc("badge-abc-123").update({
      name: "Hijacked Fox",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(bobDb.collection("public_badges").doc("badge-abc-123").delete());
  await assertFails(
    bobDb
      .collection("public_badges")
      .doc("spoof-badge")
      .set(validPublicBadgePayload(ALICE_UID))
  );

  // Alice can update and delete her own badge
  await assertSucceeds(
    aliceBadgeRef.update({
      tagline: "Updated live on cloud!",
      avatarUrl: "https://cdn.example.com/ember-v2.png",
      refImageUrls: ["https://cdn.example.com/ember-ref-v2.png"],
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertSucceeds(aliceBadgeRef.delete());
});

// --- 5. IMAGE URL VALIDATION (NFC REMOTE IMAGES) ---
test("Image URLs: allows valid public HTTPS URLs and rejects http/file/javascript/oversized/excessive lists", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const sonaCol = aliceDb.collection("users").doc(ALICE_UID).collection("fursonas");
  const taggedCol = aliceDb.collection("users").doc(ALICE_UID).collection("tagged");

  // Valid empty avatarUrl & empty refImageUrls
  await assertSucceeds(
    sonaCol.doc("sona-empty-urls").set(
      validFursonaPayload(ALICE_UID, { avatarUrl: "", refImageUrls: [] })
    )
  );

  // Valid 4 ref URLs
  await assertSucceeds(
    taggedCol.doc("tagged-four-refs").set(
      validTaggedPayload(ALICE_UID, {
        avatarUrl: "https://images.example.org/p/fox.webp",
        refImageUrls: [
          "https://images.example.org/r1.png",
          "https://images.example.org/r2.png",
          "https://images.example.org/r3.png",
          "https://images.example.org/r4.png",
        ],
      })
    )
  );

  // Reject insecure http:// avatarUrl
  await assertFails(
    sonaCol.doc("bad-http").set(
      validFursonaPayload(ALICE_UID, { avatarUrl: "http://example.com/a.png" })
    )
  );

  // Reject file:// and javascript: schemes
  await assertFails(
    sonaCol.doc("bad-file").set(
      validFursonaPayload(ALICE_UID, { avatarUrl: "file:///etc/passwd" })
    )
  );
  await assertFails(
    taggedCol.doc("bad-js").set(
      validTaggedPayload(ALICE_UID, { avatarUrl: "javascript:alert(1)" })
    )
  );

  // Reject embedded credentials in URL
  await assertFails(
    sonaCol.doc("bad-creds").set(
      validFursonaPayload(ALICE_UID, { avatarUrl: "https://user:pass@example.com/a.png" })
    )
  );

  // Reject oversized URL (> 300 chars)
  await assertFails(
    sonaCol.doc("bad-long-url").set(
      validFursonaPayload(ALICE_UID, {
        avatarUrl: "https://cdn.example.com/" + "a".repeat(290) + ".png",
      })
    )
  );

  // Reject > 4 refImageUrls
  await assertFails(
    sonaCol.doc("too-many-refs").set(
      validFursonaPayload(ALICE_UID, {
        refImageUrls: [
          "https://cdn.example.com/1.png",
          "https://cdn.example.com/2.png",
          "https://cdn.example.com/3.png",
          "https://cdn.example.com/4.png",
          "https://cdn.example.com/5.png",
        ],
      })
    )
  );

  // Reject invalid second element in refImageUrls
  await assertFails(
    taggedCol.doc("bad-second-ref").set(
      validTaggedPayload(ALICE_UID, {
        refImageUrls: [
          "https://cdn.example.com/1.png",
          "http://insecure.example.com/2.png",
        ],
      })
    )
  );
});
