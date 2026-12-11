const { onCall, HttpsError } = require('firebase-functions/v2/https');
const admin = require('firebase-admin');
const crypto = require('crypto');

admin.initializeApp();

const db = admin.firestore();
const TS = admin.firestore.Timestamp;
const FV = admin.firestore.FieldValue;

const OWNER_EMAIL = (
  process.env.OWNER_EMAIL || 'junhodorval@gmail.com'
).toLowerCase();

const MAX_TRIES = 5;
const LOCK_MIN = 10;

const DEF = {
  maxParticipants: 8,
  maxMinutes: 120
};

const opts = {
  region: 'southamerica-east1',
  enforceAppCheck: false
};

// AUTENTICAÇÃO GOOGLE

function need(req) {
  if (
    !req.auth ||
    req.auth.token.email_verified !== true ||
    req.auth.token.firebase?.sign_in_provider !== 'google.com'
  ) {
    throw new HttpsError(
      'unauthenticated',
      'Entre com uma conta Google verificada.'
    );
  }

  return req.auth;
}

function email(a) {
  return (a.token.email || '').toLowerCase();
}

// PROTEÇÃO DO PROPRIETÁRIO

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

// AUDITORIA

function log(tipo, por, alvo) {
  return db.collection('logs').add({
    tipo,
    por,
    alvo: alvo || null,
    em: FV.serverTimestamp()
  });
}

// CRIPTOGRAFIA DA SENHA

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

// CONFIGURAÇÃO DA SALA

async function room() {
  const d = await db.doc('rooms/main').get();

  return {
    ...DEF,
    sharers: [],
    ...(d.exists ? d.data() : {})
  };
}

// CADASTRO DO PROPRIETÁRIO

exports.bootstrapOwner = onCall(opts, async (req) => {
  const a = need(req);

  if (
    !OWNER_EMAIL ||
    email(a) !== OWNER_EMAIL ||
    !a.token.email_verified
  ) {
    throw new HttpsError(
      'permission-denied',
      'Conta não autorizada.'
    );
  }

  const ref = db.doc('config/owner');

  await db.runTransaction(async (t) => {
    if ((await t.get(ref)).exists) {
      throw new HttpsError(
        'already-exists',
        'Proprietário já definido.'
      );
    }

    t.set(ref, {
      uid: a.uid,
      email: OWNER_EMAIL,
      em: FV.serverTimestamp()
    });
  });

  await db.doc('allowed/' + OWNER_EMAIL).set({
    nome: 'Dono',
    canShare: true
  });

  await log('owner_bootstrap', a.uid);

  return { ok: true };
});

// DEFINIR SENHA DA SALA

exports.setRoomPassword = onCall(opts, async (req) => {
  const a = await owner(req);
  const pw = String(req.data.password || '');

  if (pw.length < 8 || pw.length > 128) {
    throw new HttpsError(
      'invalid-argument',
      'Use uma senha de 8 a 128 caracteres.'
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

// REVOGAR SESSÕES

async function revokeAll() {
  const s = await db.collection('access').get();
  const b = db.batch();

  s.forEach((d) => b.delete(d.ref));

  await b.commit();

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
    sharerUid: null
  });

  const m = await ref.collection('members').get();
  const b = db.batch();

  m.forEach((x) => b.delete(x.ref));

  await b.commit();
}

// ENTRAR NA SALA PRIVADA

exports.joinRoom = onCall(opts, async (req) => {
  const a = need(req);
  const mail = email(a);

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
  const as = await att.get();
  const now = Date.now();

  if (as.exists && as.data().lockUntil > now) {
    throw new HttpsError(
      'resource-exhausted',
      'Muitas tentativas. Aguarde alguns minutos.'
    );
  }

  const sec = (
    await db.doc('roomSecrets/main').get()
  ).data();

  if (!sec) {
    throw new HttpsError(
      'failed-precondition',
      'Senha da sala ainda não definida.'
    );
  }

  if (!eq(
    hash(String(req.data.password || ''), sec.salt),
    sec.hash
  )) {
    const c = (
      (as.exists && as.data().count) || 0
    ) + 1;

    await att.set(
      c >= MAX_TRIES
        ? {
            count: 0,
            lockUntil: now + LOCK_MIN * 60000
          }
        : {
            count: c,
            lockUntil: 0
          }
    );

    throw new HttpsError(
      'permission-denied',
      'Senha incorreta.'
    );
  }

  await att.delete().catch(() => {});

  const r = await room();

  if (r.locked && !isOwner) {
    throw new HttpsError(
      'failed-precondition',
      'Sala bloqueada pelo proprietário.'
    );
  }

  let sref;
  let sdoc;

  const act = await db.collection('sessions')
    .where('active', '==', true)
    .limit(1)
    .get();

  if (
    !act.empty &&
    act.docs[0].data().endsAt.toMillis() > now
  ) {
    sref = act.docs[0].ref;
    sdoc = act.docs[0].data();
  } else {
    if (!act.empty) {
      await endSessionDoc(act.docs[0].ref);
    }

    sdoc = {
      active: true,
      inicio: TS.now(),
      endsAt: TS.fromMillis(
        now + r.maxMinutes * 60000
      ),
      sharerUid: null,
      maxMinutes: r.maxMinutes
    };

    sref = await db.collection('sessions').add(sdoc);
  }

  const mem = await sref.collection('members').get();

  if (
    !mem.docs.some((d) => d.id === a.uid) &&
    mem.size >= r.maxParticipants
  ) {
    throw new HttpsError(
      'resource-exhausted',
      'Sala cheia.'
    );
  }

  await sref.collection('members').doc(a.uid).set({
    nome: al.data().nome || a.token.name || mail,
    mic: true,
    joinedAt: FV.serverTimestamp()
  });

  await db.doc('access/' + a.uid).set({
    sid: sref.id,
    expiresAt: sdoc.endsAt
  });

  await log('entrou', a.uid);

  return {
    sid: sref.id,
    endsAtMs: sdoc.endsAt.toMillis(),
    isOwner,
    canShare:
      isOwner ||
      !!al.data().canShare ||
      r.sharers.includes(a.uid),
    maxParticipants: r.maxParticipants
  };
});

// SAIR DA SALA

exports.leaveRoom = onCall(opts, async (req) => {
  const a = need(req);

  const ac = await db.doc('access/' + a.uid).get();

  if (!ac.exists) {
    return { ok: true };
  }

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  await sref.collection('members')
    .doc(a.uid)
    .delete()
    .catch(() => {});

  const s = await sref.get();

  if (s.exists && s.data().sharerUid === a.uid) {
    await sref.update({ sharerUid: null });
  }

  await ac.ref.delete();

  return { ok: true };
});

// COMPARTILHAMENTO DE TELA

exports.requestShare = onCall(opts, async (req) => {
  const a = need(req);
  const ac = await db.doc('access/' + a.uid).get();

  if (!ac.exists) {
    throw new HttpsError(
      'permission-denied',
      'Entre na sala primeiro.'
    );
  }

  const al = await db.doc(
    'allowed/' + email(a)
  ).get();

  const isOwner = (
    await db.doc('config/owner').get()
  ).data()?.uid === a.uid;

  if (!(isOwner || al.data()?.canShare)) {
    throw new HttpsError(
      'permission-denied',
      'Sem permissão para compartilhar.'
    );
  }

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  await db.runTransaction(async (t) => {
    const s = (await t.get(sref)).data();

    if (s.sharerUid && s.sharerUid !== a.uid) {
      throw new HttpsError(
        'already-exists',
        'Outra pessoa está compartilhando.'
      );
    }

    t.update(sref, {
      sharerUid: a.uid
    });
  });

  return { ok: true };
});

// PARAR COMPARTILHAMENTO

exports.stopShare = onCall(opts, async (req) => {
  const a = need(req);
  const ac = await db.doc('access/' + a.uid).get();

  if (!ac.exists) {
    return { ok: true };
  }

  const sref = db.doc(
    'sessions/' + ac.data().sid
  );

  const s = await sref.get();

  if (s.data().sharerUid === a.uid) {
    await sref.update({
      sharerUid: null
    });
  }

  return { ok: true };
});

// EXPULSAR JOGADOR

exports.kick = onCall(opts, async (req) => {
  const a = await owner(req);
  const uid = String(req.data.uid);

  const ac = await db.doc('access/' + uid).get();

  if (ac.exists) {
    await db.doc(
      'sessions/' +
      ac.data().sid +
      '/members/' +
      uid
    ).delete().catch(() => {});

    await ac.ref.delete();
  }

  await log('removido', a.uid, uid);

  return { ok: true };
});

// ENCERRAR TODAS AS SESSÕES

exports.revokeAllSessions = onCall(
  opts,
  async (req) => {
    const a = await owner(req);

    await revokeAll();
    await log('revogou_tudo', a.uid);

    return { ok: true };
  }
);

// FECHAR SALA

exports.closeRoom = onCall(opts, async (req) => {
  const a = await owner(req);

  if (req.data.lock !== undefined) {
    await db.doc('rooms/main').set({
      locked: !!req.data.lock
    }, { merge: true });
  }

  await revokeAll();
  await log('sala_encerrada', a.uid);

  return { ok: true };
});

// VERIFICAR PROPRIETÁRIO

exports.ownerStatus = onCall(opts, async (req) => {
  const a = need(req);
  const d = await db.doc('config/owner').get();

  return {
    isOwner: d.data()?.uid === a.uid
  };
});

// AUTORIZAR JOGADOR

exports.authorizePlayer = onCall(
  opts,
  async (req) => {
    const a = await owner(req);

    const mail = String(req.data?.email || '')
      .trim()
      .toLowerCase();

    const nome = String(req.data?.nome || '')
      .trim();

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
  }
);
