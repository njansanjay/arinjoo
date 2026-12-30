// Profile, comment ownership, and followed-source ranking for the local preview.
(() => {
  if (!prefs.customName || !prefs.name || !prefs.name.trim()) {
    prefs.name = 'User';
    save();
  }

  const content = document.querySelector('#content');
  const navigation = document.querySelector('#navigation');
  const profilePhotoSheet = document.querySelector('#profilePhotoSheet');
  const originalRender = render;
  const originalTakeDiverse = takeDiverse;
  const originalAppendStories = appendStories;
  const originalStoryImage = storyImage;
  let profilePage = 'overview';
  let editingProfile = false;
  let openCommentMenu = '';
  let editingComment = '';
  let replyingTo = '';
  let holdTimer = null;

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
      back: '<path d="M19 12H5"/><path d="m12 19-7-7 7-7"/>'
    };
    return `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths[name] || ''}</svg>`;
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
    return `<div class="profile-page"><div class="profile-toolbar"><h1>Profile</h1></div><section class="profile-hero"><button class="profile-photo" data-profile-action="photo" aria-label="Add or change profile photo">${profileAvatarMarkup()}<span class="photo-plus" aria-hidden="true">+</span></button><div class="profile-name-row"><strong>${esc(displayName())}</strong><button class="edit-profile" data-profile-action="edit" aria-label="${editingProfile ? 'Cancel edit profile' : 'Edit profile'}">${profileSvg('edit')}<span>Edit profile</span></button></div>${editingProfile ? `<form id="profileNameForm" class="profile-edit-form"><label for="profileName">Username</label><input id="profileName" name="profileName" maxlength="40" required placeholder="Enter your name" value="${esc(displayName())}"><div><button type="button" data-profile-action="edit-cancel">Cancel</button><button class="primary-button" type="submit">Save</button></div></form>` : ''}</section><nav class="profile-links" aria-label="Profile menu">${profileMenuItem('account', 'account', 'Account')}<hr class="profile-divider-partial">${profileMenuItem('preferences', 'settings', 'Settings')}<hr class="profile-divider-partial">${profileMenuItem('comments', 'comments', 'My comments', commentCount ? String(commentCount) : '')}<hr class="profile-divider-partial">${profileMenuItem('about', 'about', 'About us')}</nav><hr class="profile-divider-full"><p class="profile-version">arinjoo ${esc(window.APP_VERSION || 'beta')}</p></div>`;
  }

  function renderAccount() {
    return `<div class="profile-page">${sectionHeader()}<section class="profile-info-section"><span class="profile-info-label">EMAIL</span><strong>Not signed in</strong><p>Account sign-in is not required. You can personalize your display name, photo, and reading preferences directly in your profile.</p></section><hr class="profile-divider-partial"><section class="profile-info-section"><span class="profile-info-label">PASSWORD</span><strong>Account sign-in coming soon</strong><p>Email and password management will be available once account sync is enabled.</p><button class="disabled-action" disabled>Change password</button></section></div>`;
  }

  function renderMyComments() {
    const rows = myCommentRows();
    const body = rows.length ? rows.map(row => `<button class="my-comment-row" data-open-my-comment="${esc(encodeURIComponent(row.storyUrl))}"><span class="my-comment-story">${esc(row.title)}</span><span class="my-comment-text">${esc(row.item.text)}</span><span class="my-comment-meta">${row.item.created ? esc(new Date(row.item.created).toLocaleDateString(prefs.lang, { month: 'short', day: 'numeric', year: 'numeric' })) : 'Recent'} · Open discussion ›</span></button>`).join('<hr class="profile-divider-partial">') : '<div class="profile-info-section"><strong>No comments yet</strong><p>Comments you write on stories will appear here.</p></div>';
    return `<div class="profile-page">${sectionHeader()}<div class="my-comments-list">${body}</div></div>`;
  }

  function renderAbout() {
    return `<div class="profile-page">${sectionHeader()}<section class="about-section"><div class="about-mark">${brand()}</div><p>A news reader project by <button class="inline-link" data-profile-action="github">njansanjay</button>.</p><p>Source code: PolyForm Noncommercial 1.0.0.</p></section></div>`;
  }

  function updateProfileTab() {
    const button = navigation.querySelector('[data-tab="settings"]');
    if (button) button.innerHTML = `<span>${icon('profile')}</span>Profile`;
  }

  render = function (...args) {
    originalRender.apply(this, args);
    updateProfileTab();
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
      if (button.dataset.profileAction === 'signout') { alert('You are currently using a guest profile with no signed-in account.'); return; }
      if (button.dataset.profileAction === 'github') {
        const url = 'https://github.com/njansanjay';
        if (window.AndroidShare?.openExternalLink) AndroidShare.openExternalLink(url); else window.open(url, '_blank', 'noopener');
        return;
      }
      if (button.dataset.openMyComment) { openCommentsFor(decodeURIComponent(button.dataset.openMyComment)); return; }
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
    originalContentChange.call(content, event);
    if (event.target.id === 'name') {
      const value = event.target.value.trim();
      prefs.name = value || 'User';
      prefs.customName = Boolean(value && value !== 'User');
      save();
    }
  };

  content.addEventListener('submit', event => {
    if (event.target.id !== 'profileNameForm') return;
    event.preventDefault();
    const name = document.querySelector('#profileName').value.trim();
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
    if (!f || !prefs.channels?.length || f.items.length < 2) return;
    const followed = f.items.filter(isFollowedStory);
    const recommended = f.items.filter(story => !isFollowedStory(story));
    const quota = followedQuota();
    f.items = [...followed.slice(0, quota), ...recommended, ...followed.slice(quota)];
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

  function addRecommendationDivider() {
    if (tab !== 'home' || !prefs.channels?.length) return;
    const container = document.querySelector('.home-scroll');
    const posts = container && [...container.querySelectorAll('.post')];
    if (!posts || container.querySelector('.feed-divider')) return;
    let followedCount = 0;
    const stories = feeds.home.items;
    while (followedCount < followedQuota() && followedCount < stories.length && isFollowedStory(stories[followedCount])) followedCount++;
    if (posts.length <= followedCount) return;
    if (posts[followedCount]) posts[followedCount].insertAdjacentHTML('beforebegin', '<div class="feed-divider"><span>Recommended for you</span></div>');
    else container.querySelector('.load-tail')?.insertAdjacentHTML('beforebegin', '<div class="feed-divider"><span>Recommended for you</span></div>');
  }

  appendStories = function (which, batch, offset) {
    originalAppendStories(which, batch, offset);
    if (which === 'home') { prioritizeExistingHome(); addRecommendationDivider(); }
  };

  storyImage = function (story, mode) {
    return originalStoryImage(story, mode).replace('<span class="image-credit">Illustrative photo</span>', '');
  };

  render();
})();
