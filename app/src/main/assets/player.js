/*
 * Runs in a broadcaster's live page and in the player frames in it, and does what a viewer would
 * otherwise do with the pointer: refuse optional cookies, press play and turn the sound on.
 * __zapperPlayer(false) tells whether the player is ready to be shown full screen,
 * __zapperPlayer(true) makes it full screen, and __zapperSignIn() tells whether the site asks the
 * viewer to sign in; that is left to the viewer. It never accepts cookies and never touches adverts.
 */
window.__zapperPlayer || (() => {
  const selector = '__SELECTOR__';
  const PLAYER_HOSTS = ['clevercast.com', 'rambla.be', 'focus-wtv.be'];
  const top = window === window.top;
  if (!top && !PLAYER_HOSTS.some((h) => location.hostname === h || location.hostname.endsWith('.' + h))) return;

  const REFUSE = [
    '#cookiescript_reject', '.brnln-ckwll-b', '#disagree-btn', '#didomi-notice-disagree-button',
    '.didomi-continue-without-agreeing', '#btn-toggle-disagree', '#cmpbntnotxt', '.cmpboxbtnno',
  ];
  const REFUSE_TEXT = new RegExp('^(alles |alle cookies |cookies )?(weigeren|afwijzen)$|^weiger alle( cookies)?$|' +
    '^(alleen|enkel) (de )?(strikt )?noodzakelijke?( cookies)?$|^ik ga niet akkoord$|^reject all$', 'i');
  const PLAY = '.vjs-big-play-button, .bmpui-ui-hugeplaybacktogglebutton, .shaka-play-button, .shaka-small-play-button';
  const LOOK_FOR_COOKIES_MS = 60000;
  const started = Date.now();
  const clicked = new WeakSet();
  let playTries = 0;
  let audibleSince = 0;
  let userDecides = false;
  let softened = false;

  const deep = (root, query) => [...(root.shadowRoot || root).querySelectorAll('*')].flatMap(
    (e) => (e.matches(query) ? [e] : []).concat(e.shadowRoot ? deep(e, query) : []));
  const visible = (e) => {
    const box = e.getBoundingClientRect();
    return box.width > 0 && box.height > 0 && getComputedStyle(e).visibility !== 'hidden';
  };
  const press = (e) => { clicked.add(e); e.click(); };
  const player = () => (top ? selector && document.querySelector(selector) : document.documentElement);

  const refuseCookies = () => {
    // Google's question has no refuse button: open the choices, where only
    // the "legitimate interests" are on, switch those off too, and confirm.
    const google = document.querySelector('.fc-consent-root');
    if (google) {
      const confirm = google.querySelector('.fc-confirm-choices');
      if (confirm && visible(confirm)) {
        google.querySelectorAll('input.fc-preference-legitimate-interest:checked').forEach((i) => i.click());
        if (!clicked.has(confirm)) press(confirm);
        return;
      }
      const manage = google.querySelector('.fc-cta-manage-options');
      if (manage && visible(manage) && !clicked.has(manage)) return press(manage);
    }
    const buttons = deep(document, 'button, a, [role=button], ' + REFUSE.join(', '));
    const refuse = buttons.find((b) => visible(b) && !clicked.has(b) &&
      (b.matches(REFUSE.join(', ')) || REFUSE_TEXT.test(b.textContent.trim().replace(/\s+/g, ' '))));
    if (refuse) press(refuse);
  };

  const videos = () => {
    const box = player();
    return box ? deep(box, 'video').filter((v) => v.title !== 'Advertisement' && v.getBoundingClientRect().width >= 200) : [];
  };

  const play = () => {
    const found = videos();
    if (!found.some((v) => v.currentSrc) || found.some((v) => !v.paused) || playTries >= 6) return;
    // The player's own button first: it also starts what the site wants before the video.
    if (++playTries % 2 === 0) return;
    const button = deep(player(), PLAY)[0];
    if (button && playTries < 5) button.click();
    else found[0].play().catch(() => {});
  };

  // The part of the page to show full screen: the player around the video, without lists or text beside it.
  const screen = () => {
    const outer = player();
    if (!outer || outer.tagName === 'IFRAME') return outer;
    const video = videos().find((v) => !v.paused);
    if (!video) return null;
    const size = video.getBoundingClientRect();
    let box = video;
    for (let e = video; e && e !== outer.parentElement; e = e.parentElement || e.getRootNode().host) {
      const area = e.getBoundingClientRect();
      if (area.height <= size.height * 1.05 && area.width <= size.width * 1.05) box = e; else break;
    }
    return box;
  };

  // Some players mute themselves again after an advert, so keep the sound on until it has been on
  // for a while and the viewer clicks: from then on the mute button is theirs.
  // Adverts before a stream are clearly louder than the stream, so those play softer.
  const ADVERT_VOLUME = 0.5;
  const sound = () => {
    const box = player();
    const all = box ? deep(box, 'video') : [];
    const hasStream = all.some((v) => v.currentSrc.startsWith('blob:'));
    const isAdvert = (v) => v.title === 'Advertisement' || (hasStream && !!v.currentSrc && !v.currentSrc.startsWith('blob:'));
    all.filter((v) => isAdvert(v) && !userDecides && v.volume > ADVERT_VOLUME).forEach((v) => { v.volume = ADVERT_VOLUME; softened = true; });
    const live = videos().find((v) => !v.paused);
    // Players hand the volume of the advert on to the stream.
    if (live && !isAdvert(live) && softened && !userDecides && live.volume === ADVERT_VOLUME) {
      live.volume = 1;
      softened = false;
    }
    if (!live || userDecides) return;
    if (live.muted || live.volume === 0) {
      console.log('Zapper: sound on');
      live.muted = false;
      if (live.volume === 0) live.volume = 1;
      audibleSince = 0;
    } else if (!audibleSince) audibleSince = Date.now();
  };
  // The live streams differ in loudness, so louder ones are turned down to one common level. Only
  // streams that the player itself puts together can be measured; the others stay as they are.
  const LEVEL = -26;
  const MOST = -14;
  const levelled = new WeakSet();
  const level = () => {
    const live = videos().find((v) => !v.paused && !v.muted && v.currentSrc.startsWith('blob:') && !levelled.has(v));
    if (!live) return;
    levelled.add(live);
    const context = new AudioContext({ latencyHint: 'playback' });
    // Taking over the sound while the browser holds it back would make it silent.
    const start = setTimeout(() => context.close(), 5000);
    context.resume().then(() => {
      clearTimeout(start);
      if (context.state !== 'running') return;
      const source = context.createMediaElementSource(live);
      const meter = context.createAnalyser();
      const gain = context.createGain();
      meter.fftSize = 8192;
      source.connect(meter);
      source.connect(gain).connect(context.destination);
      const samples = new Float32Array(meter.fftSize);
      let power = 0;
      let heard = 0;
      setInterval(() => {
        meter.getFloatTimeDomainData(samples);
        const now = samples.reduce((sum, s) => sum + s * s, 0) / samples.length;
        if (now < 1e-5) return;
        // A quick first impression, then an average over some ten seconds.
        heard++;
        power += (now - power) / Math.min(heard, 40);
        const decibels = Math.max(MOST, Math.min(0, LEVEL - 10 * Math.log10(power)));
        gain.gain.setTargetAtTime(10 ** (decibels / 20), context.currentTime, 0.5);
        if (heard === 40) console.log('Zapper: level ' + decibels.toFixed(1) + ' dB');
      }, 250);
    }).catch((e) => console.log('Zapper: level ' + e));
  };

  addEventListener('pointerdown', (e) => {
    if (e.isTrusted && audibleSince && Date.now() - audibleSince > 5000) userDecides = true;
  }, true);

  // Themax has programmes on demand instead of a live channel: start one of those that the page of
  // the channel puts first, a different one each time. Signed out, the same button leads to the
  // sign-in page, and Themax returns here afterwards. Never presses a button that asks for money.
  const onDemand = top && selector && location.hostname.endsWith('themax.be');
  const signIn = () => onDemand && location.pathname.startsWith('/auth');
  const PAID = /abonne|betaal|koop|huur|subscribe|rent|buy/i;
  let path = '';
  let pathSince = 0;
  let starts = 0;
  const startProgramme = () => {
    if (location.pathname !== path) {
      path = location.pathname;
      pathSince = Date.now();
      starts = 0;
    }
    if (signIn() || document.querySelector(selector + ' video') || Date.now() - pathSince < 4000 * (starts + 1) || starts >= 4) return;
    const buttons = [...document.querySelectorAll('button.play')].filter((b) =>
      visible(b) && !PAID.test(b.textContent) && !b.closest('.slick-cloned'));
    if (!buttons.length) return;
    starts++;
    // On a programme's own page the first button is the programme, the others are its episodes.
    const programme = /^\/(v|vs|video|series)\//.test(path);
    buttons[programme ? 0 : Math.floor(Math.random() * buttons.length)].click();
  };

  setInterval(() => {
    try {
      if (top && Date.now() - started < LOOK_FOR_COOKIES_MS) refuseCookies();
      if (onDemand) startProgramme();
      if (top || selector.includes('iframe')) { play(); sound(); level(); }
    } catch (e) { console.log('Zapper: ' + e); }
  }, 1000);

  window.__zapperSignIn = signIn;
  window.__zapperPlayer = (fullScreen) => {
    const box = top && screen();
    if (!box) return false;
    let area = box.getBoundingClientRect();
    if (area.width < 200 || area.height < 100) return false;
    if (area.top < 0 || area.bottom > innerHeight) {
      box.scrollIntoView({ block: 'center' });
      area = box.getBoundingClientRect();
    }
    // Not while something covers it, such as a cookie question.
    const front = box.getRootNode().elementFromPoint(area.left + area.width / 2, area.top + area.height / 2);
    if (!front || !(box.contains(front) || front.contains(box))) return false;
    if (fullScreen) box.requestFullscreen().catch((e) => console.log('Zapper: ' + e));
    return true;
  };
})();
