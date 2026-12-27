const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "aliceUid123";
const BOB = "bobUid456";
const CHARLIE = "charlieUid789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function futureDate(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function profilePayload(uid, username, displayName) {
  const ts = pastDate(5000);
  return {
    userId: uid,
    username,
    displayName,
    bio: "Photographer & traveler",
    followersCount: 0,
    followingCount: 0,
    postsCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function postPayload(authorId, username, displayName) {
  const ts = pastDate(5000);
  return {
    authorId,
    authorUsername: username,
    authorDisplayName: displayName,
    mediaType: "photo",
    mediaData: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
    aspectRatio: 1.0,
    caption: "Golden hour rooftop",
    location: "Tokyo",
    likesCount: 0,
    commentsCount: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function storyPayload(authorId, username, displayName) {
  const ts = pastDate(5000);
  return {
    authorId,
    authorUsername: username,
    authorDisplayName: displayName,
    mediaType: "text",
    caption: "Hello Prism!",
    bgPalette: 1,
    viewCount: 0,
    expiresAtMs: Date.now() + 86400000,
    createdAt: ts,
  };
}

function sortedPair(u1, u2) {
  return [u1, u2].sort();
}

function convId(u1, u2) {
  return sortedPair(u1, u2).join("_");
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("profiles").get());
  await assertFails(db.collection("posts").get());
  await assertFails(db.collection("stories").get());
  await assertFails(db.collection("follows").get());
  await assertFails(db.collection("conversations").get());
  await assertFails(db.collection("profiles").doc(ALICE).set(profilePayload(ALICE, "alice", "Alice")));
});

test("Profiles: owner create/edit, block ghost fields, block cross-user edit, reject future timestamp", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE).set(profilePayload(ALICE, "alice", "Alice Chen"))
  );

  // Ghost field & future timestamp rejected
  await assertFails(
    bobDb.collection("profiles").doc(BOB).set({
      ...profilePayload(BOB, "bob", "Bob"),
      isAdmin: true,
    })
  );
  await assertFails(
    bobDb.collection("profiles").doc(BOB).set({
      ...profilePayload(BOB, "bob", "Bob"),
      createdAt: futureDate(),
    })
  );

  // Cross-user profile edit rejected
  await assertFails(
    bobDb.collection("profiles").doc(ALICE).update({
      displayName: "Hacked",
      updatedAt: pastDate(1000),
    })
  );

  // Owner partial edit succeeds & preserves createdAt
  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE).update({
      bio: "Film & daylight",
      updatedAt: pastDate(1000),
    })
  );

  // Owner postsCount +1 succeeds
  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE).update({
      postsCount: 1,
      updatedAt: pastDate(500),
    })
  );

  // Owner cannot forge followersCount
  await assertFails(
    aliceDb.collection("profiles").doc(ALICE).update({
      followersCount: 999,
      updatedAt: pastDate(400),
    })
  );
});

test("Follows: atomic batch follow/unfollow updates counters; standalone forgery fails", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("profiles").doc(ALICE).set(profilePayload(ALICE, "alice", "Alice"));
    await db.collection("profiles").doc(BOB).set(profilePayload(BOB, "bob", "Bob"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();

  // Standalone followersCount increment without follow doc fails
  await assertFails(
    aliceDb.collection("profiles").doc(BOB).update({
      followersCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Self-follow fails
  await assertFails(
    aliceDb.collection("follows").doc(`${ALICE}_${ALICE}`).set({
      followerId: ALICE,
      followingId: ALICE,
      createdAt: pastDate(1000),
    })
  );

  // Atomic follow batch succeeds
  const followBatch = aliceDb.batch();
  followBatch.set(aliceDb.collection("follows").doc(`${ALICE}_${BOB}`), {
    followerId: ALICE,
    followingId: BOB,
    createdAt: pastDate(1000),
  });
  followBatch.update(aliceDb.collection("profiles").doc(BOB), {
    followersCount: 1,
    updatedAt: pastDate(1000),
  });
  followBatch.update(aliceDb.collection("profiles").doc(ALICE), {
    followingCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(followBatch.commit());

  // Atomic unfollow batch succeeds
  const unfollowBatch = aliceDb.batch();
  unfollowBatch.delete(aliceDb.collection("follows").doc(`${ALICE}_${BOB}`));
  unfollowBatch.update(aliceDb.collection("profiles").doc(BOB), {
    followersCount: 0,
    updatedAt: pastDate(500),
  });
  unfollowBatch.update(aliceDb.collection("profiles").doc(ALICE), {
    followingCount: 0,
    updatedAt: pastDate(500),
  });
  await assertSucceeds(unfollowBatch.commit());
});

test("Posts: create, reject @DocumentId id key, atomic like/unlike, comments, and delete ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.collection("posts").doc("post1").set(postPayload(ALICE, "alice", "Alice"))
  );

  // Reject explicit id field inside document body
  await assertFails(
    aliceDb.collection("posts").doc("post2").set({
      id: "post2",
      ...postPayload(ALICE, "alice", "Alice"),
    })
  );

  // Bob cannot edit Alice's caption or delete Alice's post
  await assertFails(
    bobDb.collection("posts").doc("post1").update({
      caption: "Vandalized",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("posts").doc("post1").delete());

  // Bob atomic like batch succeeds
  const likeBatch = bobDb.batch();
  likeBatch.set(bobDb.collection("posts").doc("post1").collection("likes").doc(BOB), {
    userId: BOB,
    createdAt: pastDate(1000),
  });
  likeBatch.update(bobDb.collection("posts").doc("post1"), {
    likesCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(likeBatch.commit());

  // Bob adds comment and bumps commentsCount
  const commentBatch = bobDb.batch();
  commentBatch.set(bobDb.collection("posts").doc("post1").collection("comments").doc("c1"), {
    postId: "post1",
    authorId: BOB,
    authorUsername: "bob",
    text: "Incredible light!",
    createdAt: pastDate(800),
  });
  commentBatch.update(bobDb.collection("posts").doc("post1"), {
    commentsCount: 1,
    updatedAt: pastDate(800),
  });
  await assertSucceeds(commentBatch.commit());

  // Author can delete their own post
  await assertSucceeds(aliceDb.collection("posts").doc("post1").delete());
});

test("Stories: create, atomic viewCount increment, owner delete only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.collection("stories").doc("story1").set(storyPayload(ALICE, "alice", "Alice"))
  );

  // Atomic view batch succeeds
  const viewBatch = bobDb.batch();
  viewBatch.set(bobDb.collection("stories").doc("story1").collection("views").doc(BOB), {
    viewerId: BOB,
    createdAt: pastDate(1000),
  });
  viewBatch.update(bobDb.collection("stories").doc("story1"), {
    viewCount: 1,
  });
  await assertSucceeds(viewBatch.commit());

  // Non-owner cannot delete story
  await assertFails(bobDb.collection("stories").doc("story1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("story1").delete());
});

test("Conversations & Messages: strict participant isolation and story_reply support", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const cid = convId(ALICE, BOB);
  const participants = sortedPair(ALICE, BOB);
  const ts = pastDate(3000);

  await assertSucceeds(
    aliceDb.collection("conversations").doc(cid).set({
      participantIds: participants,
      userAId: ALICE,
      userAName: "Alice",
      userAUsername: "alice",
      userBId: BOB,
      userBName: "Bob",
      userBUsername: "bob",
      lastMessageText: "Loved your sunset story!",
      lastMessageSenderId: ALICE,
      lastMessageType: "story_reply",
      lastMessageAt: ts,
      unreadBy: [BOB],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("conversations").doc(cid).collection("messages").doc("m1").set({
      conversationId: cid,
      participantIds: participants,
      senderId: ALICE,
      text: "Loved your sunset story!",
      messageType: "story_reply",
      storyId: "story1",
      storyPreview: "Hello Prism!",
      storyAuthorUsername: "bob",
      createdAt: ts,
    })
  );

  // Filtered Kotlin query succeeds for participant
  await assertSucceeds(
    bobDb.collection("conversations").where("participantIds", "array-contains", BOB).get()
  );
  await assertSucceeds(
    bobDb
      .collection("conversations")
      .doc(cid)
      .collection("messages")
      .where("participantIds", "array-contains", BOB)
      .get()
  );

  // Third-party Charlie is completely blocked
  await assertFails(charlieDb.collection("conversations").doc(cid).get());
  await assertFails(charlieDb.collection("conversations").get());
  await assertFails(
    charlieDb.collection("conversations").doc(cid).collection("messages").doc("m1").get()
  );
  // Unfiltered query on messages subcollection fails for third party
  await assertFails(
    charlieDb.collection("conversations").doc(cid).collection("messages").get()
  );
  // Filtered query scoped to Charlie safely returns zero docs (never leaks Alice/Bob messages)
  const charlieSnap = await assertSucceeds(
    charlieDb
      .collection("conversations")
      .doc(cid)
      .collection("messages")
      .where("participantIds", "array-contains", CHARLIE)
      .get()
  );
  if (!charlieSnap.empty) {
    throw new Error("Third party received messages they do not belong to!");
  }
});

test("Saved posts: strictly private to owner", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("saved").doc("post1").set({
      postId: "post1",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE).collection("saved").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("saved").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("saved").doc("post1").get());
});
