// Profile, comment ownership, and followed-source ranking for the local preview.
(() => {
  const loadAuth = () => {
    try { return JSON.parse(localStorage.getItem('arik-auth')) || {}; } catch { return {}; }
  };
  let auth = {
    signedIn: false,
    method: '',
    email: '',
    accounts: {},
    locationAsked: false,
    location: null,
    ...loadAuth()
  };
  const saveAuth = () => localStorage.setItem('arik-auth', JSON.stringify(auth));

  if (!prefs.customName && (!prefs.name || !prefs.name.trim())) {
    prefs.name = 'User';
    save();
  }

  const appRoot = document.querySelector('.app');
  const content = document.querySelector('#content');
  const navigation = document.querySelector('#navigation');
  const profilePhotoSheet = document.querySelector('#profilePhotoSheet');
  const originalRender = render;
  const originalTakeDiverse = takeDiverse;
  const originalAppendStories = appendStories;
  const originalStoryImage = storyImage;
  const originalOpenChannel = openChannel;
  const originalRenderChannelStory = renderChannelStory;
  let profilePage = 'overview';
  let editingProfile = false;
  let authMode = 'signin';
  let authError = '';
  let showAuthPassword = false;
  let locationBusy = false;
  let locationError = '';
  let openCommentMenu = '';
  let editingComment = '';
  let replyingTo = '';
  let holdTimer = null;
  let localFeed = { city: '', region: '', items: [], status: 'idle', request: 0 };
  let localRequestCounter = 0;
  const channelPreviewCache = new Map();

  const getUserCity = () => String(auth.location?.city || '').trim();
  const applyBaseThemeAndScale = () => {
    document.documentElement.lang = prefs.lang;
    document.documentElement.style.setProperty('--scale', prefs.size);
    document.body.classList.toggle('dark', effectiveTheme() === 'dark');
  };
  const normalizePublisher = name => String(name || '').toLowerCase().replace(/^the\s+/, '').replace(/[^\p{L}\p{N}]/gu, '');
  const followedPublishers = () => new Set((prefs.channels || []).map(normalizePublisher));
  const isFollowedStory = story => followedPublishers().has(normalizePublisher(story?.source));
  const followedQuota = () => Math.min(3, (prefs.channels || []).length) * 5;
  const displayName = () => (prefs.name && prefs.name.trim() ? prefs.name.trim() : 'User');
  const initials = value => String(value || 'A').trim().charAt(0).toUpperCase() || 'A';

  function ensureCommentNode(value, index) {
    const item = typeof value === 'string'
      ? { text: value, name: displayName(), created: 0, liked: false, owner: true }
      : (value || {});
    if (!item.name) item.name = displayName();
    if (typeof item.owner !== 'boolean') item.owner = true;
    if (!Array.isArray(item.replies)) item.replies = [];
    if (!item.id) item.id = `local-${item.created || index}-${index}`;
    item.replies = item.replies.map((reply, replyIndex) => ensureCommentNode(reply, replyIndex));
    return item;
  }

  function commentsForStory(storyUrl) {
    const items = comments[storyUrl] || [];
    comments[storyUrl] = items.map((item, index) => ensureCommentNode(item, index));
    return comments[storyUrl];
  }

  commentItems = function () {
    return commentsForStory(current || '');
  };

  function nodeAtPath(path) {
    const parts = String(path).split('.').map(Number);
    let list = commentItems();
    let node = null;
    for (const part of parts) {
      node = list[part];
      if (!node) return null;
      list = node.replies;
    }
    return node;
  }

  function removeNodeAtPath(path) {
    const parts = String(path).split('.').map(Number);
    let list = commentItems();
    for (let index = 0; index < parts.length - 1; index++) {
      const parent = list[parts[index]];
      if (!parent) return false;
      list = parent.replies;
    }
    if (!list[parts.at(-1)]) return false;
    list.splice(parts.at(-1), 1);
    return true;
  }

  function commentAvatar(name, small = false) {
    if (prefs.profilePhoto && name === displayName()) return `<span class="comment-avatar${small ? ' small' : ''}"><img src="${esc(prefs.profilePhoto)}" alt=""></span>`;
    return `<span class="comment-avatar${small ? ' small' : ''}">${esc(initials(name))}</span>`;
  }

  function commentNodeMarkup(item, path, depth = 0) {
    const menuOpen = openCommentMenu === path && item.owner;
    const replies = item.replies.map((reply, index) => commentNodeMarkup(reply, `${path}.${index}`, depth + 1)).join('');
    const date = item.created ? new Date(item.created).toLocaleDateString(prefs.lang, { month: 'short', day: 'numeric' }) : '';
    return `<article class="comment-row${depth ? ' comment-reply' : ''}" data-comment-path="${esc(path)}" style="--reply-depth:${Math.min(depth, 3)}">${commentAvatar(item.name)}<div class="comment-body"><div class="comment-heading"><strong>${esc(item.name)}</strong><time>${esc(date)}</time></div><p>${esc(item.text)}</p><div class="comment-tools"><button data-comment-reply="${esc(path)}">Reply</button>${item.owner ? `<button class="comment-more" data-comment-menu="${esc(path)}" aria-label="More comment options" aria-expanded="${menuOpen}">•••</button>` : ''}</div>${menuOpen ? `<div class="comment-menu"><button data-comment-edit="${esc(path)}">Edit</button><button class="danger-text" data-comment-delete="${esc(path)}">Delete</button></div>` : ''}${replies ? `<div class="comment-replies">${replies}</div>` : ''}</div><button class="comment-heart ${item.liked ? 'on' : ''}" data-comment-like="${esc(path)}" aria-label="Like comment" aria-pressed="${!!item.liked}">${icon(item.liked ? 'liked' : 'like')}</button></article>`;
  }

  showComments = function () {
    const items = commentItems();
    const list = document.querySelector('#commentList');
    const scrollPosition = list.scrollTop;
    list.innerHTML = items.length
      ? items.map((item, index) => commentNodeMarkup(item, String(index))).join('')
      : '<div class="comment-empty"><strong>No comments yet</strong><p>Start the conversation.</p></div>';
    list.scrollTop = scrollPosition;
    const composer = document.querySelector('.composer-avatar');
    if (composer) composer.innerHTML = prefs.profilePhoto ? `<img src="${esc(prefs.profilePhoto)}" alt="">` : esc(initials(displayName()));
    const input = document.querySelector('#commentInput');
    input.placeholder = editingComment ? 'Edit your comment…' : replyingTo ? `Reply to ${nodeAtPath(replyingTo)?.name || 'comment'}…` : t(16);
    document.querySelector('#send').innerHTML = icon('send');
    document.querySelector('#send').setAttribute('aria-label', editingComment ? 'Save comment' : replyingTo ? 'Post reply' : t(17));
  };

  function focusComposer() {
    const input = document.querySelector('#commentInput');
    input.focus();
    input.setSelectionRange(input.value.length, input.value.length);
  }

  document.querySelector('#commentList').onclick = event => {
    const button = event.target.closest('button');
    if (!button) return;
    if (button.hasAttribute('data-comment-menu')) {
      openCommentMenu = openCommentMenu === button.dataset.commentMenu ? '' : button.dataset.commentMenu;
      showComments();
      return;
    }
    if (button.hasAttribute('data-comment-edit')) {
      const path = button.dataset.commentEdit;
      const item = nodeAtPath(path);
      if (!item?.owner) return;
      openCommentMenu = '';
      editingComment = path;
      replyingTo = '';
      document.querySelector('#commentInput').value = item.text;
      showComments();
      focusComposer();
      return;
    }
    if (button.hasAttribute('data-comment-delete')) {
      const path = button.dataset.commentDelete;
      const item = nodeAtPath(path);
      if (!item?.owner || !removeNodeAtPath(path)) return;
      openCommentMenu = '';
      if (editingComment === path) editingComment = '';
      save();
      showComments();
      return;
    }
    if (button.hasAttribute('data-comment-reply')) {
      replyingTo = button.dataset.commentReply;
      editingComment = '';
      openCommentMenu = '';
      document.querySelector('#commentInput').value = '';
      showComments();
      focusComposer();
      return;
    }
    if (button.hasAttribute('data-comment-like')) {
      const item = nodeAtPath(button.dataset.commentLike);
      if (!item) return;
      item.liked = !item.liked;
      save();
      showComments();
    }
  };

  const commentList = document.querySelector('#commentList');
  commentList.addEventListener('pointerdown', event => {
    if (event.target.closest('button')) return;
    const row = event.target.closest('[data-comment-path]');
    const item = row && nodeAtPath(row.dataset.commentPath);
    if (!item?.owner) return;
    clearTimeout(holdTimer);
    holdTimer = setTimeout(() => {
      openCommentMenu = row.dataset.commentPath;
      showComments();
    }, 600);
  });
  for (const eventName of ['pointerup', 'pointercancel', 'pointerleave']) commentList.addEventListener(eventName, () => clearTimeout(holdTimer));
  commentList.addEventListener('contextmenu', event => {
    const row = event.target.closest('[data-comment-path]');
    const item = row && nodeAtPath(row.dataset.commentPath);
    if (!item?.owner) return;
    event.preventDefault();
    openCommentMenu = row.dataset.commentPath;
    showComments();
  });

  document.querySelector('#commentForm').onsubmit = event => {
    event.preventDefault();
    const input = document.querySelector('#commentInput');
    const value = input.value.trim();
    if (!value) return;
    const items = commentItems();
    if (editingComment) {
      const item = nodeAtPath(editingComment);
      if (item?.owner) { item.text = value; item.edited = Date.now(); }
    } else if (replyingTo) {
      const parent = nodeAtPath(replyingTo);
      if (parent) parent.replies.push({ id: `reply-${Date.now()}`, text: value, name: displayName(), created: Date.now(), liked: false, owner: true, replies: [] });
    } else {
      items.push({ id: `comment-${Date.now()}`, text: value, name: displayName(), created: Date.now(), liked: false, owner: true, replies: [] });
    }
    editingComment = '';
    replyingTo = '';
    openCommentMenu = '';
    input.value = '';
    save();
    showComments();
    commentList.scrollTop = commentList.scrollHeight;
  };

  function myCommentRows() {
    const rows = [];
    for (const storyUrl of Object.keys(comments)) {
      const title = findStory(storyUrl)?.title || saved[storyUrl]?.title || 'News story';
      function add(items, prefix = '') {
        items.forEach((item, index) => {
          const path = prefix ? `${prefix}.${index}` : String(index);
          if (item.owner) rows.push({ storyUrl, title, item, path });
          add(item.replies, path);
        });
      }
      add(commentsForStory(storyUrl));
    }
    return rows.sort((a, b) => (b.item.created || 0) - (a.item.created || 0));
  }

  function profileSvg(name) {
    const paths = {
      avatar: '<circle cx="12" cy="8.5" r="4"/><path d="M4.5 20.5c1.5-4.3 4.4-6.2 7.5-6.2s6 1.9 7.5 6.2"/>',
      edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
      account: '<circle cx="12" cy="12" r="9.5"/><circle cx="12" cy="9.5" r="3"/><path d="M6.5 18.8c1.3-2.9 3.4-4.3 5.5-4.3s4.2 1.4 5.5 4.3"/>',
      settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33H9a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82V9c.26.6.77 1 1.51 1H21a2 2 0 1 1 0 4h-.09c-.74 0-1.25.4-1.51 1Z"/>',
      comments: '<path d="M21 11.5a8.5 8.5 0 0 1-8.5 8.5 9.8 9.8 0 0 1-3.8-.8L3 21l1.4-4.5A8.5 8.5 0 1 1 21 11.5Z"/>',
      about: '<circle cx="12" cy="12" r="9.5"/><path d="M12 16v-4"/><path d="M12 8h.01"/>',
      next: '<path d="m9 6 6 6-6 6"/>',
      back: '<path d="M19 12H5"/><path d="m12 19-7-7 7-7"/>',
      location: '<path d="M12 21s-6.5-5.8-6.5-11a6.5 6.5 0 1 1 13 0c0 5.2-6.5 11-6.5 11Z"/><circle cx="12" cy="10" r="2.4"/>',
      eye: '<path d="M2 12s3.8-6.5 10-6.5S22 12 22 12s-3.8 6.5-10 6.5S2 12 2 12Z"/><circle cx="12" cy="12" r="2.8"/>'
    };
    return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || ''}</svg>`;
  }

  function googleMarkSvg() {
    return '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="#EA4335" d="M12 10.2v3.9h5.5c-.24 1.25-.96 2.31-2.04 3.02l3.3 2.56c1.92-1.77 3.04-4.38 3.04-7.48 0-.72-.06-1.41-.19-2.08H12Z"/><path fill="#4285F4" d="M12 22c2.75 0 5.06-.91 6.75-2.46l-3.3-2.56c-.91.61-2.08.98-3.45.98-2.65 0-4.9-1.79-5.7-4.2H2.89v2.64A10 10 0 0 0 12 22Z"/><path fill="#FBBC05" d="M6.3 13.76a6 6 0 0 1 0-3.52V7.6H2.89a10 10 0 0 0 0 8.8l3.41-2.64Z"/><path fill="#34A853" d="M12 6.04c1.5 0 2.84.52 3.9 1.53l2.92-2.92C17.05 3 14.74 2 12 2a10 10 0 0 0-9.11 5.6l3.41 2.64c.8-2.41 3.05-4.2 5.7-4.2Z"/></svg>';
  }

  function renderAuthScreen() {
    const isSignup = authMode === 'signup';
    return `<div class="auth-screen"><div class="auth-brand">${brand()}</div><div class="auth-head"><h1>${isSignup ? 'Create account' : 'Sign in'}</h1><p>${isSignup ? 'Sign up to personalize your news feed.' : 'Sign in to continue to arinjoo.'}</p></div>${authError ? `<p class="auth-error" role="alert">${esc(authError)}</p>` : ''}<form id="authForm" class="auth-form">${isSignup ? '<div class="auth-field"><label for="authName">Name</label><input id="authName" name="authName" type="text" maxlength="40" autocomplete="name" placeholder="User"></div>' : ''}<div class="auth-field"><label for="authEmail">Email</label><input id="authEmail" name="authEmail" type="email" required autocomplete="email" placeholder="you@example.com"></div><div class="auth-field"><label for="authPassword">Password</label><div class="auth-password-wrap"><input id="authPassword" name="authPassword" type="${showAuthPassword ? 'text' : 'password'}" required minlength="6" autocomplete="${isSignup ? 'new-password' : 'current-password'}" placeholder="Enter password"><button type="button" class="auth-eye" data-auth-action="toggle-password" aria-label="${showAuthPassword ? 'Hide password' : 'Show password'}">${profileSvg('eye')}</button></div></div><button class="auth-submit" type="submit">${isSignup ? 'Sign up' : 'Sign in'}</button></form><p class="auth-switch">${isSignup ? 'Already have an account?' : "Don't have an account?"} <button type="button" class="inline-link" data-auth-mode="${isSignup ? 'signin' : 'signup'}">${isSignup ? 'Sign in' : 'Sign up'}</button></p><div class="auth-or"><span>or</span></div><button type="button" class="google-button" data-auth-action="google">${googleMarkSvg()}<span>Continue with Google</span></button></div>`;
  }

  function renderLocationPrompt() {
    return `<div class="auth-screen location-screen"><div class="auth-brand">${brand()}</div><div class="location-hero"><span class="location-pin">${profileSvg('location')}</span><h1>Local news from your city</h1><p>Allow location access to see stories from your town or city first on Home, followed by news from all places.</p></div>${locationError ? `<p class="auth-error" role="status">${esc(locationError)}</p>` : ''}<div class="location-actions"><button type="button" class="auth-submit" data-location-action="allow" ${locationBusy ? 'disabled' : ''}>${locationBusy ? 'Finding your city…' : 'Allow location'}</button><button type="button" class="location-skip" data-location-action="skip" ${locationBusy ? 'disabled' : ''}>Not now</button></div></div>`;
  }

  function profileAvatarMarkup() {
    return prefs.profilePhoto
      ? `<img src="${esc(prefs.profilePhoto)}" alt="Profile photo">`
      : `<span class="profile-default-avatar">${profileSvg('avatar')}</span>`;
  }

  function sectionHeader() {
    return `<div class="profile-subhead"><button class="profile-back-btn" data-profile-action="back" aria-label="Back to profile">${profileSvg('back')}</button></div>`;
  }

  function profileMenuItem(section, iconName, label, meta = '') {
    return `<button class="profile-link-row" data-profile-section="${section}"><span class="profile-link-icon">${profileSvg(iconName)}</span><span class="profile-link-label">${esc(label)}</span>${meta ? `<span class="profile-link-meta">${esc(meta)}</span>` : ''}<span class="profile-link-next">${profileSvg('next')}</span></button>`;
  }

  function renderOverview() {
    const commentCount = myCommentRows().length;
    return `<div class="profile-page"><div class="profile-toolbar"><h1>Profile</h1><button class="edit-profile" data-profile-action="edit" aria-label="${editingProfile ? 'Cancel edit profile' : 'Edit profile'}">${profileSvg('edit')}<span>${editingProfile ? 'Cancel' : 'Edit profile'}</span></button></div><section class="profile-hero"><button class="profile-photo" data-profile-action="photo" aria-label="Add or change profile photo">${profileAvatarMarkup()}<span class="photo-plus" aria-hidden="true">+</span></button><div class="profile-name-row"><strong>${esc(displayName())}</strong></div>${editingProfile ? `<form id="profileNameForm" class="profile-edit-form"><label for="profileName">Username</label><input id="profileName" name="profileName" maxlength="40" required placeholder="Enter your name" value="${esc(displayName())}"><div><button type="button" data-profile-action="edit-cancel">Cancel</button><button class="primary-button" type="submit">Save</button></div></form>` : ''}</section><nav class="profile-links" aria-label="Profile menu">${profileMenuItem('account', 'account', 'Account')}<hr class="profile-divider-partial">${profileMenuItem('preferences', 'settings', 'Settings')}<hr class="profile-divider-partial">${profileMenuItem('comments', 'comments', 'My comments', commentCount ? String(commentCount) : '')}<hr class="profile-divider-partial">${profileMenuItem('about', 'about', 'About us')}</nav><hr class="profile-divider-full"><p class="profile-version">arinjoo ${esc(window.APP_VERSION || 'beta')}</p></div>`;
  }

  function renderAccount() {
    const city = getUserCity();
    const locationText = city ? [city, auth.location?.region].filter(Boolean).join(', ') : 'Not shared';
    return `<div class="profile-page">${sectionHeader()}<section class="profile-info-section"><span class="profile-info-label">EMAIL</span><strong>${esc(auth.email || 'Not signed in')}</strong><p>${auth.method === 'google' ? 'Signed in with Google.' : 'Signed in with email.'}</p></section><hr class="profile-divider-partial"><section class="profile-info-section"><span class="profile-info-label">LOCATION</span><strong>${esc(locationText)}</strong><p>Used to recommend local town or city news first in Home.</p><button type="button" class="inline-link account-inline-btn" data-location-action="allow">${city ? 'Update location' : 'Allow location'}</button></section><hr class="profile-divider-partial"><section class="profile-info-section"><button type="button" class="account-signout-link" data-profile-action="signout">Sign out</button></section></div>`;
  }

  function renderMyComments() {
    const rows = myCommentRows();
    const body = rows.length ? rows.map(row => `<button class="my-comment-row" data-open-my-comment="${esc(encodeURIComponent(row.storyUrl))}"><span class="my-comment-story">${esc(row.title)}</span><span class="my-comment-text">${esc(row.item.text)}</span><span class="my-comment-meta">${row.item.created ? esc(new Date(row.item.created).toLocaleDateString(prefs.lang, { month: 'short', day: 'numeric', year: 'numeric' })) : 'Recent'} · Open discussion ›</span></button>`).join('<hr class="profile-divider-partial">') : '<div class="profile-info-section"><strong>No comments yet</strong><p>Comments you write on stories will appear here.</p></div>';
    return `<div class="profile-page">${sectionHeader()}<div class="my-comments-list">${body}</div></div>`;
  }

  function renderAbout() {
    return `<div class="profile-page">${sectionHeader()}<section class="about-section"><div class="about-mark">${brand()}</div><p>An open source news reader project by <button class="inline-link" data-profile-action="github">njansanjay</button>.</p></section></div>`;
  }

  function updateProfileTab() {
    const button = navigation.querySelector('[data-tab="settings"]');
    if (button) button.innerHTML = `<span>${icon('profile')}</span>Profile`;
  }

  function fetchLocalHomeNews(force = false) {
    const city = getUserCity();
    if (!city || !auth.signedIn || !auth.locationAsked) return;
    if (!force && localFeed.city === city && localFeed.lang === prefs.lang && (localFeed.status === 'loading' || localFeed.status === 'ready')) return;
    localFeed.city = city;
    localFeed.region = auth.location?.region || '';
    localFeed.lang = prefs.lang;
    localFeed.status = 'loading';
    const id = ++localRequestCounter;
    localFeed.request = id;
    if (window.AndroidShare?.fetchLocalNews) {
      AndroidShare.fetchLocalNews(prefs.lang, city, localFeed.region, String(id));
    } else {
      localFeed.status = 'idle';
    }
  }

  function storyDedupKey(story) {
    return `${story?.title || ''}|${story?.source || ''}`.toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
  }

  function mergeLocalIntoHome() {
    const f = feeds.home;
    if (!f || !localFeed.items.length || selectedChannel) return;
    const localUrls = new Set(localFeed.items.map(canonical));
    const localTitles = new Set(localFeed.items.map(storyDedupKey));
    const rest = f.items.filter(story => !story._local && !localUrls.has(canonical(story)) && !localTitles.has(storyDedupKey(story)));
    f.items = [...localFeed.items, ...rest];
    if (f.status === 'empty' && f.items.length) f.status = 'ready';
  }

  function addHomeDividers() {
    if (tab !== 'home' || selectedChannel) return;
    const container = document.querySelector('.home-scroll');
    if (!container) return;
    container.querySelectorAll('.feed-divider').forEach(el => el.remove());
    const posts = [...container.querySelectorAll('.post')];
    const stories = feeds.home.items;
    let localCount = 0;
    while (localCount < stories.length && stories[localCount]?._local) localCount++;
    if (localCount > 0) {
      const titleEl = container.querySelector('.home-title');
      if (titleEl) titleEl.innerHTML = `<strong>${esc(getUserCity())}</strong><span>Local news first</span>`;
      if (posts.length > localCount) {
        posts[localCount].insertAdjacentHTML('beforebegin', '<div class="feed-divider"><span>All places</span></div>');
      } else if (posts.length > 0) {
        container.querySelector('.load-tail')?.insertAdjacentHTML('beforebegin', '<div class="feed-divider"><span>All places</span></div>');
      }
    }
    if (prefs.channels?.length) {
      let followedEnd = localCount;
      while (followedEnd < localCount + followedQuota() && followedEnd < stories.length && isFollowedStory(stories[followedEnd])) followedEnd++;
      if (followedEnd > localCount && posts.length > followedEnd && posts[followedEnd]) {
        posts[followedEnd].insertAdjacentHTML('beforebegin', '<div class="feed-divider"><span>Recommended for you</span></div>');
      }
    }
  }

  window.receiveLocalNewsBatch = (id, xmls) => {
    if (id !== localFeed.request) return;
    const parsed = [];
    for (const xml of xmls || []) {
      try { parsed.push(...parseNews(xml)); } catch {}
    }
    const seenUrls = new Set();
    const seenTitles = new Set();
    const fresh = parsed
      .sort((a, b) => Date.parse(b.date) - Date.parse(a.date))
      .filter(story => {
        const u = canonical(story);
        const k = storyDedupKey(story);
        if (seenUrls.has(u) || seenTitles.has(k)) return false;
        seenUrls.add(u);
        seenTitles.add(k);
        return true;
      })
      .slice(0, 12)
      .map(story => ({ ...story, _local: true }));
    localFeed.items = fresh;
    localFeed.status = 'ready';
    if (tab === 'home') {
      const scroller = document.querySelector('.home-scroll');
      const position = scroller?.scrollTop || 0;
      render();
      const refreshed = document.querySelector('.home-scroll');
      if (refreshed) refreshed.scrollTop = position;
    }
  };

  window.receiveGoogleAccount = email => {
    const clean = String(email || '').trim();
    if (!clean) return;
    auth.signedIn = true;
    auth.method = 'google';
    auth.email = clean;
    authError = '';
    saveAuth();
    if (!prefs.customName && (!prefs.name || !prefs.name.trim())) {
      prefs.name = 'User';
      save();
    }
    render();
    if (auth.locationAsked && getUserCity()) fetchLocalHomeNews();
  };

  window.receiveGoogleAccountError = () => {
    authError = 'No Google account was available on this device. Please sign in with email and password.';
    render();
  };

  window.receiveUserLocation = (city, region, country, status) => {
    locationBusy = false;
    const cleanCity = String(city || '').trim();
    const cleanRegion = String(region || '').trim();
    const cleanCountry = String(country || '').trim();
    const wasAsked = auth.locationAsked;
    if (status === 'granted' && (cleanCity || cleanRegion)) {
      const resolvedCity = cleanCity || cleanRegion;
      const changed = resolvedCity !== getUserCity();
      auth.location = { city: resolvedCity, region: cleanRegion, country: cleanCountry };
      auth.locationAsked = true;
      locationError = '';
      saveAuth();
      if (changed || !localFeed.items.length) fetchLocalHomeNews(true);
      if (!wasAsked || tab === 'home' || (tab === 'settings' && profilePage === 'account')) render();
      return;
    }
    if (!wasAsked) {
      if (status === 'denied') {
        auth.locationAsked = true;
        locationError = '';
        saveAuth();
      } else {
        locationError = 'Could not detect your town or city right now. Turn on device location or tap Not now.';
      }
      render();
    }
  };

  render = function (...args) {
    if (!auth.signedIn) {
      applyBaseThemeAndScale();
      navigation.hidden = true;
      appRoot?.classList.add('auth-active');
      content.innerHTML = renderAuthScreen();
      return;
    }
    if (!auth.locationAsked) {
      applyBaseThemeAndScale();
      navigation.hidden = true;
      appRoot?.classList.add('auth-active');
      content.innerHTML = renderLocationPrompt();
      return;
    }
    navigation.hidden = false;
    appRoot?.classList.remove('auth-active');
    if (tab === 'home' && !selectedChannel) mergeLocalIntoHome();
    originalRender.apply(this, args);
    updateProfileTab();
    if (tab === 'home') {
      if (getUserCity() && localFeed.status === 'idle') fetchLocalHomeNews();
      addHomeDividers();
      return;
    }
    if (tab !== 'settings') return;
    if (profilePage === 'preferences') {
      const settings = content.querySelector('.settings');
      if (settings) {
        settings.querySelector('h1')?.remove();
        settings.querySelector('.profile')?.remove();
        settings.querySelector('#name')?.closest('.setting')?.remove();
        if (!settings.querySelector('.profile-subhead')) {
          settings.insertAdjacentHTML('afterbegin', `<div class="profile-subhead preferences-head"><button class="profile-back-btn" data-profile-action="back" aria-label="Back to profile">${profileSvg('back')}</button></div>`);
        }
      }
      return;
    }
    if (profilePage === 'account') content.innerHTML = renderAccount();
    else if (profilePage === 'comments') content.innerHTML = renderMyComments();
    else if (profilePage === 'about') content.innerHTML = renderAbout();
    else content.innerHTML = renderOverview();
  };

  const originalNavigationClick = navigation.onclick;
  navigation.onclick = event => {
    const button = event.target.closest('[data-tab]');
    if (button?.dataset.tab === 'settings') { profilePage = 'overview'; editingProfile = false; }
    else if (button) profilePage = 'overview';
    originalNavigationClick.call(navigation, event);
  };

  function openCommentsFor(storyUrl, path = '') {
    current = storyUrl;
    editingComment = path;
    replyingTo = '';
    openCommentMenu = '';
    showComments();
    document.querySelector('#commentsTitle').textContent = 'Comments';
    document.querySelector('#comments').showModal();
    if (path) {
      const item = nodeAtPath(path);
      document.querySelector('#commentInput').value = item?.text || '';
      showComments();
      focusComposer();
    }
  }

  const originalContentClick = content.onclick;
  content.onclick = event => {
    const button = event.target.closest('button');
    if (button?.dataset.authMode) {
      authMode = button.dataset.authMode;
      authError = '';
      render();
      return;
    }
    if (button?.dataset.authAction === 'toggle-password') {
      showAuthPassword = !showAuthPassword;
      const pw = document.querySelector('#authPassword');
      if (pw) {
        pw.type = showAuthPassword ? 'text' : 'password';
        button.setAttribute('aria-label', showAuthPassword ? 'Hide password' : 'Show password');
      }
      return;
    }
    if (button?.dataset.authAction === 'google') {
      authError = '';
      if (window.AndroidShare?.signInWithGoogle) {
        AndroidShare.signInWithGoogle();
      } else {
        const emailInput = document.querySelector('#authEmail')?.value.trim();
        const fallbackEmail = emailInput && emailInput.includes('@') ? emailInput : 'user@gmail.com';
        window.receiveGoogleAccount(fallbackEmail);
      }
      return;
    }
    if (button?.dataset.locationAction === 'allow') {
      locationError = '';
      if (window.AndroidShare?.requestLocationPermission) {
        locationBusy = true;
        if (!auth.locationAsked) render();
        AndroidShare.requestLocationPermission();
      } else if (navigator.geolocation) {
        locationBusy = true;
        if (!auth.locationAsked) render();
        navigator.geolocation.getCurrentPosition(
          async pos => {
            try {
              const res = await fetch(`https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=${pos.coords.latitude}&longitude=${pos.coords.longitude}&localityLanguage=en`);
              const data = await res.json();
              window.receiveUserLocation(data.city || data.locality || '', data.principalSubdivision || '', data.countryName || '', 'granted');
            } catch {
              window.receiveUserLocation('', '', '', 'unavailable');
            }
          },
          () => window.receiveUserLocation('', '', '', 'denied'),
          { timeout: 8000 }
        );
      } else {
        window.receiveUserLocation('', '', '', 'unavailable');
      }
      return;
    }
    if (button?.dataset.locationAction === 'skip') {
      auth.locationAsked = true;
      locationError = '';
      saveAuth();
      render();
      return;
    }
    if (tab === 'settings' && button) {
      if (button.dataset.profileSection) {
        profilePage = button.dataset.profileSection;
        editingProfile = false;
        render();
        return;
      }
      if (button.dataset.profileAction === 'back') { profilePage = 'overview'; editingProfile = false; render(); return; }
      if (button.dataset.profileAction === 'edit') {
        editingProfile = !editingProfile;
        render();
        if (editingProfile) {
          const input = document.querySelector('#profileName');
          input?.focus();
          input?.setSelectionRange(input.value.length, input.value.length);
        }
        return;
      }
      if (button.dataset.profileAction === 'edit-cancel') { editingProfile = false; render(); return; }
      if (button.dataset.profileAction === 'photo') { profilePhotoSheet.showModal(); return; }
      if (button.dataset.profileAction === 'signout') {
        auth.signedIn = false;
        authError = '';
        profilePage = 'overview';
        editingProfile = false;
        tab = 'home';
        saveAuth();
        render();
        return;
      }
      if (button.dataset.profileAction === 'github') {
        const url = 'https://github.com/njansanjay';
        if (window.AndroidShare?.openExternalLink) AndroidShare.openExternalLink(url); else window.open(url, '_blank', 'noopener');
        return;
      }
      if (button.dataset.openMyComment) { openCommentsFor(decodeURIComponent(button.dataset.openMyComment)); return; }
    }
    if (button && (button.dataset.action === 'refresh' || button.dataset.action === 'retry') && tab === 'home' && getUserCity()) {
      fetchLocalHomeNews(true);
    }
    const followButton = event.target.closest('button[data-action="follow"]');
    const commentButton = event.target.closest('button[data-action="comment"]');
    originalContentClick.call(content, event);
    if (followButton && tab === 'home') prioritizeExistingHome();
    if (commentButton) {
      document.querySelector('#commentsTitle').textContent = 'Comments';
      showComments();
    }
  };

  const originalContentChange = content.onchange;
  content.onchange = event => {
    const id = event.target.id;
    if (id === 'profileName' || id === 'authName' || id === 'authEmail' || id === 'authPassword') return;
    originalContentChange.call(content, event);
    if (id === 'lang') {
      localFeed.status = 'idle';
      localFeed.items = [];
      if (getUserCity()) fetchLocalHomeNews(true);
    }
    if (id === 'name') {
      const value = event.target.value.trim();
      prefs.name = value || 'User';
      prefs.customName = Boolean(value && value !== 'User');
      save();
    }
  };

  content.addEventListener('submit', event => {
    if (event.target.id === 'authForm') {
      event.preventDefault();
      const email = (document.querySelector('#authEmail')?.value || '').trim().toLowerCase();
      const password = document.querySelector('#authPassword')?.value || '';
      const rawName = (document.querySelector('#authName')?.value || '').trim();
      if (!email || !email.includes('@')) {
        authError = 'Enter a valid email address.';
        render();
        return;
      }
      if (password.length < 6) {
        authError = 'Password must be at least 6 characters.';
        render();
        return;
      }
      auth.accounts = auth.accounts || {};
      const existing = auth.accounts[email];
      if (authMode === 'signup') {
        auth.accounts[email] = { password, name: rawName || existing?.name || 'User' };
        if (rawName) {
          prefs.name = rawName;
          prefs.customName = rawName !== 'User';
          save();
        }
      } else if (existing && existing.password && existing.password !== password) {
        authError = 'Incorrect password for this account.';
        render();
        return;
      } else if (!existing) {
        auth.accounts[email] = { password, name: prefs.customName ? displayName() : 'User' };
      } else if (existing.name && existing.name !== 'User' && !prefs.customName) {
        prefs.name = existing.name;
        prefs.customName = true;
        save();
      }
      auth.signedIn = true;
      auth.method = 'email';
      auth.email = email;
      authError = '';
      saveAuth();
      render();
      if (auth.locationAsked && getUserCity()) fetchLocalHomeNews();
      return;
    }
    if (event.target.id !== 'profileNameForm') return;
    event.preventDefault();
    const name = (document.querySelector('#profileName')?.value || '').trim();
    prefs.name = name || 'User';
    prefs.customName = Boolean(name && name !== 'User');
    save();
    editingProfile = false;
    render();
  });

  const originalHandleBack = window.handleBack;
  window.handleBack = () => {
    const dialog = document.querySelector('dialog[open]');
    if (dialog) {
      dialog.close();
      return true;
    }
    if (!auth.signedIn || !auth.locationAsked) return false;
    if (tab === 'settings') {
      if (profilePage !== 'overview') {
        profilePage = 'overview';
        editingProfile = false;
        render();
        return true;
      }
      if (editingProfile) {
        editingProfile = false;
        render();
        return true;
      }
    }
    return originalHandleBack ? originalHandleBack() : false;
  };

  profilePhotoSheet.addEventListener('click', event => {
    const button = event.target.closest('[data-photo-source]');
    if (!button) return;
    profilePhotoSheet.close();
    const source = button.dataset.photoSource;
    if (source === 'gallery' && window.AndroidShare?.chooseProfilePhoto) AndroidShare.chooseProfilePhoto();
    else if (source === 'camera' && window.AndroidShare?.takeProfilePhoto) AndroidShare.takeProfilePhoto();
    else {
      const picker = document.createElement('input');
      picker.type = 'file'; picker.accept = 'image/*'; picker.capture = source === 'camera' ? 'environment' : '';
      picker.onchange = () => { if (picker.files?.[0]) readProfilePhoto(picker.files[0]); };
      picker.click();
    }
  });

  function readProfilePhoto(file) {
    const reader = new FileReader();
    reader.onload = () => {
      const image = new Image();
      image.onload = () => {
        const scale = Math.min(1, 512 / Math.max(image.naturalWidth, image.naturalHeight));
        const canvas = document.createElement('canvas');
        canvas.width = Math.max(1, Math.round(image.naturalWidth * scale));
        canvas.height = Math.max(1, Math.round(image.naturalHeight * scale));
        canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
        receiveProfilePhoto(canvas.toDataURL('image/jpeg', 0.84));
      };
      image.src = String(reader.result);
    };
    reader.readAsDataURL(file);
  }

  receiveProfilePhoto = data => {
    if (typeof data !== 'string' || !data.startsWith('data:image/')) return;
    prefs.profilePhoto = data;
    save();
    render();
  };
  profilePhotoError = () => alert('The photo could not be opened. Please try another image.');

  function prioritizeExistingHome() {
    const f = feeds.home;
    if (!f || f.items.length < 2) return;
    const local = f.items.filter(story => story._local);
    const nonLocal = f.items.filter(story => !story._local);
    if (prefs.channels?.length) {
      const followed = nonLocal.filter(isFollowedStory);
      const recommended = nonLocal.filter(story => !isFollowedStory(story));
      const quota = followedQuota();
      f.items = [...local, ...followed.slice(0, quota), ...recommended, ...followed.slice(quota)];
    } else {
      f.items = [...local, ...nonLocal];
    }
    const scroller = document.querySelector('.home-scroll');
    const position = scroller?.scrollTop || 0;
    render();
    const refreshed = document.querySelector('.home-scroll');
    if (refreshed) refreshed.scrollTop = position;
  }

  takeDiverse = function (feed, count) {
    if (feed !== feeds.home || !prefs.channels?.length) return originalTakeDiverse(feed, count);
    const result = [];
    const quota = followedQuota();
    const recent = feed.items.slice(-3).map(publisherKey);
    const lastSeen = new Map();
    feed.items.forEach((story, index) => lastSeen.set(publisherKey(story), index));
    while (result.length < count && feed.pending.length) {
      const needsFollowed = feed.items.length + result.length < quota;
      let candidates = feed.pending.map((story, index) => ({ story, index })).filter(entry => isFollowedStory(entry.story) === needsFollowed);
      if (!candidates.length) candidates = feed.pending.map((story, index) => ({ story, index }));
      let chosen = null;
      for (const entry of candidates) {
        const source = publisherKey(entry.story);
        if (recent.includes(source)) continue;
        const seen = lastSeen.get(source) ?? -1;
        if (!chosen || seen < chosen.seen) chosen = { ...entry, seen };
      }
      if (!chosen) chosen = candidates.find(entry => publisherKey(entry.story) !== recent.at(-1)) || candidates[0];
      if (!chosen) break;
      const story = feed.pending.splice(chosen.index, 1)[0];
      result.push(story);
      lastSeen.set(publisherKey(story), feed.items.length + result.length - 1);
      recent.push(publisherKey(story));
      if (recent.length > 3) recent.shift();
    }
    return result;
  };

  appendStories = function (which, batch, offset) {
    originalAppendStories(which, batch, offset);
    if (which === 'home') { prioritizeExistingHome(); addHomeDividers(); }
  };

  storyImage = function (story, mode) {
    return originalStoryImage(story, mode).replace('<span class="image-credit">Illustrative photo</span>', '');
  };

  // Instagram-style 3D cube swipe transition between channels in #channelViewer.
  const channelViewer = document.querySelector('#channelViewer');
  const channelStories = document.querySelector('#channelStories');
  let cubeStage = null;
  let cubeNeighbor = null;
  if (channelViewer && channelStories) {
    cubeStage = document.createElement('div');
    cubeStage.className = 'cube-stage';
    cubeNeighbor = document.createElement('div');
    cubeNeighbor.id = 'channelCubeNeighbor';
    cubeNeighbor.className = 'cube-face-neighbor';
    cubeNeighbor.hidden = true;
    channelStories.parentNode.insertBefore(cubeStage, channelStories);
    cubeStage.appendChild(channelStories);
    cubeStage.appendChild(cubeNeighbor);
  }

  function channelNeighborHtml(name) {
    if (!name) return '';
    const cached = channelPreviewCache.get(name);
    if (cached) return cached;
    const story = allStories()
      .filter(item => item.source === name)
      .sort((a, b) => Date.parse(b.date) - Date.parse(a.date))[0];
    return `<div class="story-progress"><i class="seen"></i></div><div class="channel-story-header"><span class="source-avatar">${esc(name.charAt(0))}</span><div><strong>${esc(name)}</strong><small>Top stories${story ? ' · ' + esc(dateText(story.date)) : ''}</small></div></div>${story ? `<div class="channel-story-photo">${storyImage(story, 'channel')}</div><div class="channel-story-caption"><h2>${esc(story.title)}</h2><p>${esc(story.summary || '')}</p></div>` : '<div class="channel-empty">Loading top stories…</div>'}`;
  }

  renderChannelStory = function (...args) {
    originalRenderChannelStory.apply(this, args);
    if (channelName && channelStories) channelPreviewCache.set(channelName, channelStories.innerHTML);
  };

  openChannel = function (name, direction = 0) {
    originalOpenChannel.call(this, name, 0);
    if (channelStories) channelStories.classList.remove('slide-next', 'slide-prev');
  };

  if (cubeStage) {
    let cubeDrag = null;
    let cubeAnimating = false;

    const resetCubeStage = () => {
      cubeStage.style.transition = 'none';
      cubeStage.style.transform = '';
      channelStories.style.transform = '';
      channelStories.style.filter = '';
      cubeNeighbor.hidden = true;
      cubeNeighbor.style.transform = '';
      cubeNeighbor.style.filter = '';
      cubeNeighbor.classList.remove('cube-left', 'cube-right');
      cubeAnimating = false;
    };

    const setCubeAngle = (angle, dir, width) => {
      const half = width / 2;
      cubeStage.style.transform = `translateZ(${-half}px) rotateY(${angle}deg)`;
      channelStories.style.transform = `rotateY(0deg) translateZ(${half}px)`;
      const ratio = Math.min(1, Math.abs(angle) / 90);
      channelStories.style.filter = `brightness(${1 - ratio * 0.28})`;
      if (dir !== 0 && !cubeNeighbor.hidden) {
        const neighborAngle = dir > 0 ? 90 : -90;
        cubeNeighbor.style.transform = `rotateY(${neighborAngle}deg) translateZ(${half}px)`;
        cubeNeighbor.style.filter = `brightness(${0.72 + ratio * 0.28})`;
      }
    };

    cubeStage.addEventListener('touchstart', event => {
      event.stopPropagation();
      if (cubeAnimating || event.touches.length !== 1 || event.target.closest('#closeChannel,#channelRead,#channelRetry')) return;
      const width = channelViewer.clientWidth || window.innerWidth || 360;
      const seq = channelSequence();
      const idx = seq.indexOf(channelName);
      const nextName = idx < 0 ? (seq[0] && seq[0] !== channelName ? seq[0] : '') : (seq[idx + 1] || '');
      const prevName = idx > 0 ? seq[idx - 1] : '';
      cubeDrag = {
        x: event.touches[0].clientX,
        y: event.touches[0].clientY,
        dx: 0,
        axis: '',
        dir: 0,
        width,
        startedAt: Date.now(),
        nextName,
        prevName
      };
      cubeStage.style.transition = 'none';
    }, { capture: true, passive: true });

    cubeStage.addEventListener('touchmove', event => {
      event.stopPropagation();
      if (!cubeDrag || event.touches.length !== 1) return;
      const dx = event.touches[0].clientX - cubeDrag.x;
      const dy = event.touches[0].clientY - cubeDrag.y;
      if (!cubeDrag.axis && (Math.abs(dx) > 8 || Math.abs(dy) > 8)) {
        cubeDrag.axis = Math.abs(dx) > Math.abs(dy) ? 'x' : 'y';
      }
      if (cubeDrag.axis !== 'x') return;
      event.preventDefault();
      cubeDrag.dx = dx;
      const wantDir = dx < 0 ? 1 : -1;
      const targetName = wantDir > 0 ? cubeDrag.nextName : cubeDrag.prevName;
      if (targetName && cubeDrag.dir !== wantDir) {
        cubeDrag.dir = wantDir;
        cubeNeighbor.innerHTML = channelNeighborHtml(targetName);
        cubeNeighbor.hidden = false;
      } else if (!targetName) {
        cubeDrag.dir = 0;
        cubeNeighbor.hidden = true;
      }
      const progress = Math.max(-1, Math.min(1, dx / cubeDrag.width));
      const angle = targetName ? progress * 90 : progress * 16;
      setCubeAngle(angle, cubeDrag.dir, cubeDrag.width);
    }, { capture: true, passive: false });

    const finishCubeSwipe = event => {
      event.stopPropagation();
      if (!cubeDrag) return;
      const drag = cubeDrag;
      cubeDrag = null;
      if (drag.axis !== 'x') return;
      if (event.type === 'touchend') event.preventDefault();
      const targetName = drag.dx < 0 ? drag.nextName : drag.prevName;
      const elapsed = Date.now() - drag.startedAt;
      const shouldSwitch = Boolean(targetName) && (Math.abs(drag.dx) >= Math.min(72, drag.width * 0.22) || (Math.abs(drag.dx) >= 32 && elapsed < 220));
      const half = drag.width / 2;
      cubeAnimating = true;
      cubeStage.style.transition = 'transform 280ms cubic-bezier(0.22, 0.61, 0.36, 1)';
      if (shouldSwitch) {
        const endAngle = drag.dx < 0 ? -90 : 90;
        setCubeAngle(endAngle, drag.dir, drag.width);
        let completed = false;
        const complete = () => {
          if (completed) return;
          completed = true;
          openChannel(targetName, 0);
          resetCubeStage();
        };
        cubeStage.addEventListener('transitionend', complete, { once: true });
        setTimeout(complete, 310);
      } else {
        cubeStage.style.transform = `translateZ(${-half}px) rotateY(0deg)`;
        channelStories.style.filter = 'brightness(1)';
        let completed = false;
        const complete = () => {
          if (completed) return;
          completed = true;
          resetCubeStage();
        };
        cubeStage.addEventListener('transitionend', complete, { once: true });
        setTimeout(complete, 300);
      }
    };

    cubeStage.addEventListener('touchend', finishCubeSwipe, { capture: true, passive: false });
    cubeStage.addEventListener('touchcancel', finishCubeSwipe, { capture: true, passive: true });
  }

  if (auth.signedIn && auth.locationAsked) {
    if (getUserCity()) fetchLocalHomeNews();
    window.AndroidShare?.refreshLocationIfPermitted?.();
  }

  render();
})();
