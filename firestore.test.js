const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_01";
const BOB_UID = "bob_uid_02";
const CHARLIE_UID = "charlie_uid_03";
const OUTSIDER_UID = "outsider_uid_99";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureDate(offsetMs = 60000) {
  return new Date(Date.now() + offsetMs);
}

async function seedFamilyWithThreeMembers(familyId = "fam_squad_1") {
  const ts = pastDate(15000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("invite_codes").doc("SQUAD2026").set({
      familyId,
      familyName: "Squad Alpha",
      familyEmoji: "🎮",
      active: true,
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("families").doc(familyId).set({
      name: "Squad Alpha",
      emoji: "🎮",
      accentColorHex: "#CBA6F7",
      inviteCode: "SQUAD2026",
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      memberRoles: {
        [ALICE_UID]: "ADMIN",
        [BOB_UID]: "MEMBER",
        [CHARLIE_UID]: "MEMBER",
      },
      memberProfiles: {
        [ALICE_UID]: { name: "Alice", handle: "@alice", avatarColorHex: "#CBA6F7", pixKey: "alice@pix.br", pixCity: "SAO PAULO", steamId: "76561198000000001" },
        [BOB_UID]: { name: "Bob", handle: "@bob", avatarColorHex: "#5EEAD4", pixKey: "bob@pix.br", pixCity: "CURITIBA", steamId: "" },
        [CHARLIE_UID]: { name: "Charlie", handle: "@charlie", avatarColorHex: "#7DD3FC", pixKey: "", pixCity: "RIO", steamId: "" },
      },
      discordConfig: {
        webhookUrl: "",
        enabled: false,
      },
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });
  return familyId;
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("families").get());
  await assertFails(unauth.collection("invite_codes").doc("SQUAD2026").get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set({
      name: "Anon",
      handle: "@anon",
      avatarColorHex: "#CBA6F7",
      familyIds: [],
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profile, game_progress, and personal_wishlists enforce owner isolation & immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      name: "Alice Gamer",
      handle: "@alice",
      avatarColorHex: "#CBA6F7",
      pixKey: "alice@pix.com",
      pixCity: "SAO PAULO",
      steamId: "76561198000000001",
      familyIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ name: "Hijacked", updatedAt: pastDate() }));

  // Valid partial update succeeds (including owner-only fcmTokens)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pixCity: "CAMPINAS",
      fcmTokens: ["fcm_device_token_example_1234567890abcdef"],
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fcmTokens: ["injected_token_1234567890abcdef"],
      updatedAt: pastDate(500),
    })
  );

  // Tampering createdAt or ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Global game_progress CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("game_progress").doc("elden_ring").set({
      gameKey: "elden_ring",
      title: "Elden Ring",
      status: "PLATINADO",
      rating: 5,
      review: "Obra-prima!",
      wantCoop: true,
      beatenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("game_progress").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("game_progress").get());

  // Global personal_wishlists CRUD
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("personal_wishlists").doc("folder_1").set({
      name: "RPGs 2026",
      emoji: "⚔️",
      items: [{ title: "Silksong", platform: "Steam", estimatedPriceCents: 12000 }],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("personal_wishlists").get());
});

test("Family creation, invite code lookup, join as MEMBER, and anti-escalation guard", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("invite_codes").doc("VAULT99").set({
      familyId: "fam_01",
      familyName: "Cla Vault",
      familyEmoji: "🛡️",
      active: true,
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("families").doc("fam_01").set({
      name: "Cla Vault",
      emoji: "🛡️",
      accentColorHex: "#CBA6F7",
      inviteCode: "VAULT99",
      memberUids: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "ADMIN" },
      memberProfiles: {
        [ALICE_UID]: { name: "Alice", handle: "@alice", avatarColorHex: "#CBA6F7", pixKey: "", pixCity: "", steamId: "" },
      },
      discordConfig: { webhookUrl: "", enabled: false },
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Listing invite_codes is forbidden; single get succeeds
  await assertFails(bobDb.collection("invite_codes").get());
  await assertSucceeds(bobDb.collection("invite_codes").doc("VAULT99").get());

  // Unfiltered family list fails; filtered list succeeds for Alice
  await assertFails(aliceDb.collection("families").get());
  await assertSucceeds(aliceDb.collection("families").where("memberUids", "array-contains", ALICE_UID).get());

  // Bob CANNOT join with ADMIN role escalation
  await assertFails(
    bobDb.collection("families").doc("fam_01").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "ADMIN", [BOB_UID]: "ADMIN" },
      memberProfiles: {
        [ALICE_UID]: { name: "Alice", handle: "@alice", avatarColorHex: "#CBA6F7", pixKey: "", pixCity: "", steamId: "" },
        [BOB_UID]: { name: "Bob", handle: "@bob", avatarColorHex: "#5EEAD4", pixKey: "", pixCity: "", steamId: "" },
      },
      updatedAt: pastDate(1000),
    })
  );

  // Bob CAN join as MEMBER with active invite code
  await assertSucceeds(
    bobDb.collection("families").doc("fam_01").update({
      memberUids: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "ADMIN", [BOB_UID]: "MEMBER" },
      memberProfiles: {
        [ALICE_UID]: { name: "Alice", handle: "@alice", avatarColorHex: "#CBA6F7", pixKey: "", pixCity: "", steamId: "" },
        [BOB_UID]: { name: "Bob", handle: "@bob", avatarColorHex: "#5EEAD4", pixKey: "", pixCity: "", steamId: "" },
      },
      updatedAt: pastDate(1000),
    })
  );
});

test("STRICT 2FA Privacy: only requester and owner can read two_factor_requests, never third family member", async () => {
  const familyId = await seedFamilyWithThreeMembers();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastDate(5000);
  const exp = futureDate(300000);

  // Bob requests 2FA from Alice (account owner)
  const reqRefBob = bobDb.collection("families").doc(familyId).collection("two_factor_requests").doc("req_2fa_1");
  await assertSucceeds(
    reqRefBob.set({
      memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
      accountId: "acc_steam_1",
      requesterId: BOB_UID,
      ownerId: ALICE_UID,
      status: "PENDING",
      expiresAt: exp,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice (owner) can read and send code
  const reqRefAlice = aliceDb.collection("families").doc(familyId).collection("two_factor_requests").doc("req_2fa_1");
  await assertSucceeds(reqRefAlice.get());
  await assertSucceeds(
    reqRefAlice.update({
      status: "SENT",
      code: "K9X4M2",
      updatedAt: pastDate(1000),
    })
  );

  // Bob (requester) can read and query his requests
  await assertSucceeds(reqRefBob.get());
  await assertSucceeds(
    bobDb.collection("families").doc(familyId).collection("two_factor_requests").where("requesterId", "==", BOB_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("two_factor_requests").where("ownerId", "==", ALICE_UID).get()
  );

  // Charlie (3rd member in same family!) CANNOT get OR list the 2FA request
  await assertFails(
    charlieDb.collection("families").doc(familyId).collection("two_factor_requests").doc("req_2fa_1").get()
  );
  await assertFails(
    charlieDb.collection("families").doc(familyId).collection("two_factor_requests").where("memberUids", "array-contains", CHARLIE_UID).get()
  );
});

test("Operational subcollections enforce memberUids queries, outsider denial, and Crowdfund terminal lock", async () => {
  const familyId = await seedFamilyWithThreeMembers();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const members = [ALICE_UID, BOB_UID, CHARLIE_UID];
  const ts = pastDate(5000);

  // Shared Account
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("accounts").doc("acc_1").set({
      memberUids: members,
      name: "Steam Principal",
      platform: "Steam",
      ruleProfile: "STEAM_FAMILY",
      ownerId: ALICE_UID,
      maxOnlineSlots: 1,
      allowOfflineBypass: true,
      ownershipType: "SHARED",
      rulesNote: "Avisar antes de trocar modo",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered member list succeeds; outsider & unfiltered fail
  await assertSucceeds(
    bobDb.collection("families").doc(familyId).collection("accounts").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("families").doc(familyId).collection("accounts").get());
  await assertFails(outsiderDb.collection("families").doc(familyId).collection("accounts").doc("acc_1").get());
  await assertFails(outsiderDb.collection("families").doc(familyId).collection("accounts").get());
  await assertFails(
    outsiderDb.collection("families").doc(familyId).collection("accounts").where("memberUids", "array-contains", ALICE_UID).get()
  );
  const outsiderOwnSnap = await assertSucceeds(
    outsiderDb.collection("families").doc(familyId).collection("accounts").where("memberUids", "array-contains", OUTSIDER_UID).get()
  );
  if (outsiderOwnSnap.size !== 0) {
    throw new Error("Outsider unexpectedly read family accounts");
  }

  // Active session create + Bob nudge
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("active_sessions").doc("sess_1").set({
      memberUids: members,
      accountId: "acc_1",
      gameTitle: "Baldur's Gate 3",
      userId: ALICE_UID,
      startedAt: ts,
      estimatedEndAt: futureDate(3600000),
      offlineMode: false,
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("families").doc(familyId).collection("active_sessions").doc("sess_1").update({
      nudgedByUserId: BOB_UID,
      graceDeadlineAt: futureDate(600000),
      updatedAt: pastDate(1000),
    })
  );

  // Crowdfund terminal lock test
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("crowdfund_goals").doc("goal_1").set({
      memberUids: members,
      wishlistItemId: "wish_1",
      gameTitle: "Monster Hunter Wilds",
      targetAccountId: "acc_1",
      buyerId: ALICE_UID,
      totalCents: 29900,
      participants: [
        { userId: ALICE_UID, shareCents: 14950, paid: true },
        { userId: BOB_UID, shareCents: 14950, paid: false },
      ],
      status: "OPEN",
      createdByUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("crowdfund_goals").doc("goal_1").update({
      status: "COMPLETED",
      participants: [
        { userId: ALICE_UID, shareCents: 14950, paid: true },
        { userId: BOB_UID, shareCents: 14950, paid: true },
      ],
      updatedAt: pastDate(1000),
    })
  );
  // Non-admin (Bob) cannot modify COMPLETED crowdfund
  await assertFails(
    bobDb.collection("families").doc(familyId).collection("crowdfund_goals").doc("goal_1").update({
      status: "OPEN",
      updatedAt: pastDate(500),
    })
  );

  // Chat message + reaction update + anti-spoofing + future timestamp rejection
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("chat_messages").doc("msg_1").set({
      memberUids: members,
      senderId: ALICE_UID,
      category: "MESSAGE",
      cardType: "NONE",
      text: "Bora jogar hoje ||chefe secreto|| @bob",
      metadata: {},
      reactions: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("families").doc(familyId).collection("chat_messages").doc("msg_1").update({
      reactions: { "🔥": [BOB_UID] },
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("families").doc(familyId).collection("chat_messages").doc("msg_spoof").set({
      memberUids: members,
      senderId: ALICE_UID,
      category: "MESSAGE",
      cardType: "NONE",
      text: "Spoofed!",
      metadata: {},
      reactions: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("families").doc(familyId).collection("chat_messages").doc("msg_future").set({
      memberUids: members,
      senderId: BOB_UID,
      category: "MESSAGE",
      cardType: "NONE",
      text: "Future ts!",
      metadata: {},
      reactions: {},
      createdAt: futureDate(120000),
      updatedAt: futureDate(120000),
    })
  );

  // Subscription with optional custom percentage shares succeeds; invalid type rejected
  await assertSucceeds(
    aliceDb.collection("families").doc(familyId).collection("subscriptions").doc("sub_pct_1").set({
      memberUids: members,
      name: "Game Pass Ultimate",
      billingCycle: "MONTHLY",
      costCents: 5990,
      payerId: ALICE_UID,
      participants: [ALICE_UID, BOB_UID],
      participantShares: { [ALICE_UID]: 60, [BOB_UID]: 40 },
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("families").doc(familyId).collection("subscriptions").doc("sub_pct_bad").set({
      memberUids: members,
      name: "Bad Sub",
      billingCycle: "MONTHLY",
      costCents: 5990,
      payerId: ALICE_UID,
      participants: [ALICE_UID, BOB_UID],
      participantShares: "invalid-not-a-map",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Social Posts (Feed: Text posts + Shared Game Reviews + Reactions + Comments + Zero-trust guards)
  const socialCol = (db) => db.collection("families").doc(familyId).collection("social_posts");
  const reviewPostId = `review_${ALICE_UID}_hollow_knight`;

  await assertSucceeds(
    socialCol(aliceDb).doc("post_text_1").set({
      memberUids: members,
      authorId: ALICE_UID,
      type: "TEXT",
      text: "Alguem anima fechar o ato 3 hoje a noite? ||boss secreto||",
      gameKey: "baldurs_gate_3",
      gameTitle: "Baldur's Gate 3",
      wantCoop: true,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    socialCol(aliceDb).doc(reviewPostId).set({
      memberUids: members,
      authorId: ALICE_UID,
      type: "REVIEW",
      text: "Obra-prima de metroidvania, trilha absurda.",
      gameKey: "hollow_knight",
      gameTitle: "Hollow Knight",
      gameCoverUrl: "https://images.igdb.com/igdb/image/upload/t_cover_big/co1rgi.jpg",
      rating: 5,
      gameStatus: "PLATINADO",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member can list social_posts with memberUids filter
  await assertSucceeds(
    socialCol(bobDb).where("memberUids", "array-contains", BOB_UID).get()
  );

  const eveDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();

  // Member can check non-existent review doc before upsert; outsider is denied
  await assertSucceeds(socialCol(aliceDb).doc("review_alice_uncreated_game").get());
  await assertFails(socialCol(eveDb).doc("review_alice_uncreated_game").get());

  // Outsider cannot read or write social_posts
  await assertFails(socialCol(eveDb).doc("post_text_1").get());
  await assertFails(
    socialCol(eveDb).doc("post_eve").set({
      memberUids: [OUTSIDER_UID],
      authorId: OUTSIDER_UID,
      type: "TEXT",
      text: "Intruso",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Member (Bob) can react and comment on Alice's post
  await assertSucceeds(
    socialCol(bobDb).doc(reviewPostId).update({
      reactions: { "🔥": [BOB_UID] },
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    socialCol(bobDb).doc(reviewPostId).update({
      comments: [
        {
          id: "c_1",
          authorId: BOB_UID,
          text: "Concordo demais, melhor boss fight!",
          createdAtMillis: Date.now(),
        },
      ],
      updatedAt: pastDate(500),
    })
  );

  // Author (Alice) can edit her own review text/rating; non-author (Bob) cannot edit Alice's text
  await assertSucceeds(
    socialCol(aliceDb).doc(reviewPostId).update({
      text: "Obra-prima absoluta! Zerei com 112%.",
      rating: 5,
      gameStatus: "PLATINADO",
      wantCoop: false,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    socialCol(bobDb).doc(reviewPostId).update({
      text: "Hackeado pelo Bob",
      updatedAt: pastDate(300),
    })
  );

  // Reject spoofed authorId, empty TEXT post, and future timestamps
  await assertFails(
    socialCol(bobDb).doc("post_spoof").set({
      memberUids: members,
      authorId: ALICE_UID,
      type: "TEXT",
      text: "Spoof!",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    socialCol(bobDb).doc("post_empty_text").set({
      memberUids: members,
      authorId: BOB_UID,
      type: "TEXT",
      text: "",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    socialCol(bobDb).doc("post_future").set({
      memberUids: members,
      authorId: BOB_UID,
      type: "TEXT",
      text: "Futuro",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: futureDate(120000),
      updatedAt: futureDate(120000),
    })
  );

  // Non-author non-admin (Bob) cannot delete Alice's post; author (Alice) can delete her own post
  await assertFails(socialCol(bobDb).doc("post_text_1").delete());
  await assertSucceeds(socialCol(aliceDb).doc("post_text_1").delete());

  // Admin (Alice) can moderate/delete Bob's post
  await assertSucceeds(
    socialCol(bobDb).doc("post_bob_1").set({
      memberUids: members,
      authorId: BOB_UID,
      type: "TEXT",
      text: "Post do Bob",
      wantCoop: false,
      reactions: {},
      comments: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(socialCol(aliceDb).doc("post_bob_1").delete());

  // Member Game Progress (Shared family status: Jogando, Zerado, Platinado)
  const progCol = (db) => db.collection("families").doc(familyId).collection("member_game_progress");
  const aliceProgId = `prog_${ALICE_UID}_hollow_knight`;

  await assertSucceeds(progCol(aliceDb).doc(aliceProgId).get());
  await assertFails(progCol(eveDb).doc(aliceProgId).get());

  await assertSucceeds(
    progCol(aliceDb).doc(aliceProgId).set({
      memberUids: members,
      userId: ALICE_UID,
      gameKey: "hollow_knight",
      title: "Hollow Knight",
      status: "JOGANDO",
      rating: 4,
      wantCoop: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Friends in family can list and read Alice's progress; outsider cannot
  await assertSucceeds(progCol(bobDb).where("memberUids", "array-contains", BOB_UID).get());
  await assertSucceeds(progCol(bobDb).doc(aliceProgId).get());
  await assertFails(progCol(eveDb).doc(aliceProgId).get());

  // Author (Alice) can update status to PLATINADO; Bob cannot modify Alice's progress or spoof userId
  await assertSucceeds(
    progCol(aliceDb).doc(aliceProgId).update({
      title: "Hollow Knight",
      status: "PLATINADO",
      rating: 5,
      wantCoop: true,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    progCol(bobDb).doc(aliceProgId).update({
      status: "DROPADO",
      updatedAt: pastDate(200),
    })
  );
  await assertFails(
    progCol(bobDb).doc(`prog_${ALICE_UID}_spoof`).set({
      memberUids: members,
      userId: ALICE_UID,
      gameKey: "spoof",
      title: "Spoof",
      status: "ZERADO",
      rating: 5,
      wantCoop: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-author non-admin cannot delete Alice's progress; Alice can delete her own
  await assertFails(progCol(bobDb).doc(aliceProgId).delete());
  await assertSucceeds(progCol(aliceDb).doc(aliceProgId).delete());
});


