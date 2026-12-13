const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { initializeApp } = require('firebase-admin/app');
const { getFirestore, Timestamp: TS, FieldValue: FV } = require('firebase-admin/firestore');
const crypto = require('crypto');

initializeApp();
const db = getFirestore();

const OWNER_EMAIL = (
  process.env.OWNER_EMAIL || ''
).trim().toLowerCase();

const MAX_TRIES = 5;
const LOCK_MIN = 10;

const DEF = {
  maxParticipants: 8,
  maxMinutes: 120
};

const opts = {
  region: 'us-central1',
  enforceAppCheck: false
};

function need(req) {
  if (
    !req.auth ||
    req.auth.token.email_verified !== true ||
    req.auth.token.firebase?.sign_in_provider !== 'google.com'
  ) {
    throw new HttpsError(
      'unauthenticated',
      'Entre com Google.'
    );
  }

  return req.auth;
}

function email(a) {
  return (a.token.email || '').toLowerCase();
}

async function owner(req) {
  const a = need(req);
  const d = await db.doc('config/owner').get();

  if (!d.exists || d.data().uid !== a.uid) {
    throw new HttpsError(
      'permission-denied',
      'Acesso exclusivo do proprietário.'
    );
  }

  return a;
}

function log(tipo, por, alvo) {
  return db.collection('logs').add({
    tipo,
    por,
    alvo: alvo || null,
    em: FV.serverTimestamp()
  });
}

function hash(pw, salt) {
  return crypto.scryptSync(pw, salt, 64).toString('hex');
}

function eq(a, b) {
  return a.length === b.length &&
    crypto.timingSafeEqual(
      Buffer.from(a),
      Buffer.from(b)
    );
}

async function room() {
  const d = await db.doc('rooms/main').get();

  return {
    ...DEF,
    sharers: [],
    ...(d.exists ? d.data() : {})
  };
}

exports.bootstrapOwner = onCall(opts, async req => {
  const a = need(req);

  if (!OWNER_EMAIL || email(a) !== OWNER_EMAIL) {
    throw new HttpsError(
      'permission-denied',
      'Conta não autorizada.'
    );
  }

  const ref = db.doc('config/owner');

  await db.runTransaction(async t => {
    const d = await t.get(ref);

    if (d.exists && d.data().uid !== a.uid) {
      throw new HttpsError(
        'already-exists',
        'Proprietário já definido.'
      );
    }

    if (!d.exists) {
      t.set(ref, {
        uid: a.uid,
        email: OWNER_EMAIL,
        em: FV.serverTimestamp()
      });
    }

    t.set(db.doc('allowed/' + OWNER_EMAIL), {
      nome: 'Proprietário',
      canShare: true,
      blocked: false
    }, { merge: true });
  });

  await log('owner_bootstrap', a.uid);

  return { ok: true };
});

exports.ownerStatus = onCall(opts, async req => {
  const a = need(req);
  const d = await db.doc('config/owner').get();

  return {
    isOwner: d.data()?.uid === a.uid,
    canBootstrap: !d.exists && !!OWNER_EMAIL && email(a) === OWNER_EMAIL,
    locked: d.data()?.uid === a.uid && !!(await room()).locked
  };
});

exports.setRoomPassword = onCall(opts, async req => {
  const a = await owner(req);
  const pw = String(req.data?.password || '');

  if (!/^\d{4}$/.test(pw) && (pw.length < 8 || pw.length > 128)) {
    throw new HttpsError(
      'invalid-argument',
      'Use quatro dígitos ou uma senha de 8 a 128 caracteres.'
    );
  }

  const salt = crypto.randomBytes(16).toString('hex');

  await db.doc('roomSecrets/main').set({
    salt,
    hash: hash(pw, salt),
    v: FV.increment(1)
  }, { merge: true });

  await revokeAll();
  await log('senha_trocada', a.uid);

  return { ok: true };
});

async function revokeAll() {
  const s = await db.collection('access').get();

  for (let i = 0; i < s.docs.length; i += 400) {
    const b = db.batch();

    s.docs.slice(i, i + 400).forEach(d => {
      b.delete(d.ref);
    });

    await b.commit();
  }

  const act = await db.collection('sessions')
    .where('active', '==', true)
    .get();

  for (const d of act.docs) {
    await endSessionDoc(d.ref);
  }
}

async function endSessionDoc(ref) {
  await ref.update({
    active: false,
    fim: FV.serverTimestamp(),
    sharers: []
  });

  const m = await ref.collection('members').get();

  for (let i = 0; i < m.docs.length; i += 400) {
    const b = db.batch();

    m.docs.slice(i, i + 400).forEach(x => {
      b.delete(x.ref);
    });

    await b.commit();
  }
}

exports.joinRoom = onCall(opts, async req => {
  const a = need(req);
  const mail = email(a);
  const pw = String(req.data?.password || '');

  if (!/^\d{4}$/.test(pw) && (pw.length < 8 || pw.length > 128)) {
    throw new HttpsError(
      'invalid-argument',
      'Senha inválida.'
    );
  }

  const al = await db.doc('allowed/' + mail).get();

  if (!al.exists || al.data().blocked) {
    throw new HttpsError(
      'permission-denied',
      'Conta não autorizada.'
    );
  }

  const isOwner = (
    await db.doc('config/owner').get()
  ).data()?.uid === a.uid;

  const att = db.doc('attempts/' + a.uid);
  const now = Date.now();

  const sec = (
    await db.doc('roomSecrets/main').get()
  ).data();

  if (!sec) {
    throw new HttpsError(
      'failed-precondition',
      'O proprietário ainda não definiu a senha.'
    );
  }

  const passwordOK = eq(
    hash(pw, sec.salt),
    sec.hash
  );

  const attemptResult = await db.runTransaction(async t => {
    const as = await t.get(att);
    const previous = as.data() || {};

    if ((previous.lockUntil || 0) > Date.now()) {
      return 'locked';
    }

    if (!passwordOK) {
      const count = (previous.count || 0) + 1;

      t.set(att, count >= MAX_TRIES
        ? {
            count: 0,
            lockUntil: Date.now() + LOCK_MIN * 60000
          }
        : {
            count,
            lockUntil: 0
          }
      );

      return 'invalid';
    }

    t.delete(att);
    return 'ok';
  });

  if (attemptResult === 'locked') {
    throw new HttpsError(
      'resource-exhausted',
      'Muitas tentativas. Aguarde 10 minutos.'
    );
  }

  if (attemptResult !== 'ok') {
    throw new HttpsError(
      'permission-denied',
      'Senha incorreta.'
    );
  }

  const r = await room();

  if (r.locked && !isOwner) {
    throw new HttpsError(
      'failed-precondition',
      'Sala bloqueada.'
    );
  }

  const limit = Math.min(
    8,
    Math.max(1, Number(r.maxParticipants) || 8)
  );

  const duration = Math.min(
    120,
    Math.max(1, Number(r.maxMinutes) || 120)
  );

  const roomRef = db.doc('rooms/main');
  const accessRef = db.doc('access/' + a.uid);
  const newSession = db.collection('sessions').doc();

  const result = await db.runTransaction(async t => {
    const roomSnap = await t.get(roomRef);
    const currentRoom = roomSnap.data() || {};

    const allowed = await t.get(
      db.doc('allowed/' + mail)
    );

    const currentSecret = await t.get(
      db.doc('roomSecrets/main')
    );

    if (
      !allowed.exists ||
      allowed.data().blocked ||
      currentSecret.data()?.v !== sec.v
    ) {
      throw new HttpsError(
        'permission-denied',
        'A autorização foi alterada.'
      );
    }

    if (currentRoom.locked && !isOwner) {
      throw new HttpsError(
        'permission-denied',
        'Sala bloqueada.'
      );
    }

    let sref = newSession;
    let sdoc = null;
    let oldSession = null;

    if (currentRoom.activeSessionId) {
      const ref = db.doc(
        'sessions/' + currentRoom.activeSessionId
      );

      const existing = await t.get(ref);

      if (
        existing.exists &&
        existing.data().active &&
        existing.data().endsAt.toMillis() > Date.now()
      ) {
        sref = ref;
        sdoc = existing.data();
      } else if (existing.exists) {
        oldSession = ref;
      }
    }

    const members = await t.get(
      sref.collection('members')
    );

    const alreadyMember = members.docs.some(
      d => d.id === a.uid
    );

    if (!alreadyMember && members.size >= limit) {
      throw new HttpsError(
        'resource-exhausted',
        'Sala cheia.'
      );
    }

    if (oldSession) {
      t.update(oldSession, {
        active: false,
        sharers: [],
        fim: FV.serverTimestamp()
      });
    }

    if (!sdoc) {
      sdoc = {
        active: true,
        inicio: TS.now(),
        endsAt: TS.fromMillis(
          Date.now() + duration * 60000
        ),
        sharers: [],
        maxMinutes: duration
      };

      t.set(sref, sdoc);
    }

    t.set(roomRef, {
      activeSessionId: sref.id,
      updatedAt: FV.serverTimestamp()
    }, { merge: true });

    t.set(sref.collection('members').doc(a.uid), {
      nome: allowed.data().nome || a.token.name || mail,
      mic: true,
      joinedAt: FV.serverTimestamp()
    }, { merge: true });

    t.set(accessRef, {
      sid: sref.id,
      expiresAt: sdoc.endsAt
    });

    return {
      sid: sref.id,
      endsAtMs: sdoc.endsAt.toMillis(),
      isOwner,
      canShare: isOwner || !!allowed.data().canShare,
      maxParticipants: limit
    };
  });

  await log('entrou', a.uid);

  return result;
});

exports.leaveRoom = onCall(opts, async req => {
  const a = need(req);

  const ac = await db.doc('access/' + a.uid).get();

  if (!ac.exists) return { ok: true };

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  await db.runTransaction(async t => {
    const s = await t.get(sref);

    t.delete(sref.collection('members').doc(a.uid));
    t.delete(ac.ref);

    if (s.exists) t.update(sref, { sharers: FV.arrayRemove(a.uid) });
  });

  return { ok: true };
});

exports.requestShare = onCall(opts, async req => {
  const a = need(req);

  const ac = await db.doc('access/' + a.uid).get();

  if (
    !ac.exists ||
    ac.data().expiresAt.toMillis() <= Date.now()
  ) {
    throw new HttpsError(
      'permission-denied',
      'Sessão inválida.'
    );
  }

  const al = await db.doc(
    'allowed/' + email(a)
  ).get();

  const isOwner = (
    await db.doc('config/owner').get()
  ).data()?.uid === a.uid;

  if (
    !al.exists ||
    al.data().blocked ||
    !(isOwner || al.data().canShare)
  ) {
    throw new HttpsError(
      'permission-denied',
      'Sem permissão para compartilhar.'
    );
  }

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  await db.runTransaction(async t => {
    const snap = await t.get(sref);
    const s = snap.data();

    const member = await t.get(
      sref.collection('members').doc(a.uid)
    );

    if (
      !member.exists ||
      !s?.active ||
      s.endsAt.toMillis() <= Date.now()
    ) {
      throw new HttpsError(
        'permission-denied',
        'Sessão encerrada.'
      );
    }

    if (member.data().sharing === true) return;
    t.update(member.ref, { sharing: true });
    t.update(sref, { sharers: FV.arrayUnion(a.uid) });
  });

  return { ok: true };
});

exports.stopShare = onCall(opts, async req => {
  const a = need(req);
  const ac = await db.doc('access/' + a.uid).get();

  if (!ac.exists) return { ok: true };

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  await db.runTransaction(async t => {
    const s = await t.get(sref);

    const member = await t.get(sref.collection('members').doc(a.uid));
    if (member.exists) t.update(member.ref, { sharing: false });
    if (s.exists) t.update(sref, { sharers: FV.arrayRemove(a.uid) });
  });

  return { ok: true };
});

exports.authorizePlayer = onCall(opts, async req => {
  const a = await owner(req);

  const mail = String(req.data?.email || '')
    .trim()
    .toLowerCase();

  const nome = String(req.data?.nome || '').trim();

  if (
    !/^[^\s/@]+@[^\s/@]+\.[^\s/@]+$/.test(mail) ||
    mail.length > 254 ||
    nome.length > 80
  ) {
    throw new HttpsError(
      'invalid-argument',
      'Dados inválidos.'
    );
  }

  await db.doc('allowed/' + mail).set({
    nome: nome || mail,
    blocked: false,
    canShare: true
  }, { merge: true });

  await log('autorizado', a.uid, mail);

  return { ok: true };
});

exports.kick = onCall(opts, async req => {
  const a = await owner(req);
  const uid = String(req.data?.uid || '');

  if (!uid || uid.length > 128 || uid.includes('/')) {
    throw new HttpsError(
      'invalid-argument',
      'Usuário inválido.'
    );
  }

  if (uid === a.uid) {
    throw new HttpsError(
      'permission-denied',
      'Não é possível expulsar o proprietário.'
    );
  }

  const ac = await db.doc('access/' + uid).get();

  if (ac.exists) {
    const ref = db.doc(
      'sessions/' + ac.data().sid
    );

    await db.runTransaction(async t => {
      const s = await t.get(ref);

      t.delete(ref.collection('members').doc(uid));
      t.delete(ac.ref);

      if (s.exists) {
        t.update(ref, { sharers: FV.arrayRemove(uid) });
      }
    });
  }

  await log('removido', a.uid, uid);

  return { ok: true };
});

exports.revokeAllSessions = onCall(opts, async req => {
  const a = await owner(req);

  await revokeAll();
  await log('revogou_tudo', a.uid);

  return { ok: true };
});

exports.closeRoom = onCall(opts, async req => {
  const a = await owner(req);

  await db.doc('rooms/main').set({
    locked: req.data?.lock !== false
  }, { merge: true });

  await revokeAll();
  await log('sala_encerrada', a.uid);

  return { ok: true };
});
