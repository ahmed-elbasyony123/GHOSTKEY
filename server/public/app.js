// GhostKey Web Console v3.0 (wire protocol v2, RAM-only).
// Supports multi-contact OpenPGP DMs, AES-256-GCM groups, reply-to quotes, disappearing TTL,
// profile avatars, contact introductions, key-change warnings, .gkbackup export/import,
// bilingual EN/AR (RTL/LTR), and Light/Dark themes.

import { createCore } from './ghostkey-core.mjs';
import { getMessageReactions, getPollResults, renderBubble, isInlineImageType, isValidBase64, summarizePayload, shouldWarnUntrustedWebHost, parseRelayImportInput, createQrSvgElement, QUICK_REACTIONS } from './ghostkey-ui.mjs';
import { getStrings } from './ghostkey-i18n.mjs';

const MAX_ATTACHMENT_BYTES = 15 * 1024 * 1024;
const MAX_AVATAR_BYTES = 25 * 1024;
const DEFAULT_TTL_SECONDS = 3600;
const utf8Encoder = new TextEncoder();

function backoffMs(attempt) {
    const base = Math.min(4000 * Math.pow(2, Math.min(Math.max(attempt, 0), 10)), 60000);
    const factor = 0.8 + Math.random() * 0.4;
    return Math.min(Math.floor(base * factor), 60000);
}

export function startApp(env) {
    const doc = env.document;
    const win = env.window;
    const fetchFn = env.fetch;
    const WS = env.WebSocket;
    const core = createCore(env.openpgp, { crypto: env.crypto || win.crypto });
    const $ = (id) => doc.getElementById(id);

    const state = {
        identity: null,
        userAlias: '',
        myAvatarBase64: null,
        myAvatarHash: null,
        peer: null,                 // backward-compat pointer to active direct contact (or first contact)
        contacts: [],               // [{ dropId, alias, publicKeyArmored, fingerprint, addedAt, keyChangedWarning, avatarBase64, avatarHash }]
        contactRequests: [],        // [{ dropId, alias, fingerprint, publicKeyArmored, avatarBase64, avatarHash, receivedAt }]
        allowUnverifiedMessages: false,
        groups: [],                 // [{ id, name, groupDropId, groupReadToken, sharedKeyBase64, members, createdAt, isAdmin }]
        activeChat: null,           // { type: 'direct' | 'group', id: string } | null
        messagesByChat: new Map(),  // chatId -> msg[]
        unreadByChat: new Map(),    // chatId -> number
        seen: new Map(),            // relay record id -> 'pending' | 'done' | 'failed'
        seenNonces: new Set(),
        antiReplay: core.createAntiReplayTracker({ maxSeenIds: 4096 }),
        contactRequestReplay: core.createAntiReplayTracker({ maxSeenIds: 256, maxScopes: 256, maxSenders: 256 }),
        outgoingSeqByScope: new Map(),
        incomingChain: Promise.resolve(),
        pendingPollVotes: new Set(),
        attachment: null,
        replyToMsg: null,
        pendingPairInvite: null,
        rvExpiresAt: 0,
        rvCountdownTimer: null,
        ttlSeconds: 0,
        theme: 'light',
        themeMode: 'system',
        lang: 'en',
        activeNav: 'chats',
        settingsSubpage: 'hub',
        fontSize: 'default',
        useSystemFont: false,
        quickReactions: [...QUICK_REACTIONS],
        savedMessagesVisible: false,
        avatarPrivacyMode: 'all_verified',
        chatFolders: [],
        activeFolder: 'all',
        editingFolderId: null,
        chatListSearch: '',
        inChatSearchOpen: false,
        inChatSearchQuery: '',
        dismissedVerifyBannerIds: new Set(),
        untrustedBannerDismissed: false,
        scheduledMessages: [],
        logsCollapsed: true,
        privacyShield: true,
        e2eeReceiptsEnabled: true,
        relayApiUrl: '',
        backupRelayUrl: '',
        splitRoutingEnabled: false,
        activeRelayUrl: '',
        relayInfo: null,
        backupMode: 'export',
        ws: null,
        gen: 0,
        confirmed: false,
        authFailed: false,
        attempt: 0,
        reconnectTimer: null,
        sendChain: Promise.resolve(),
        blobUrls: [],
        disposed: false
    };

    const listeners = new win.AbortController();
    const on = (id, type, handler) => {
        const node = $(id);
        if (node) node.addEventListener(type, handler, { signal: listeners.signal });
    };

    function normalizeRelayUrl(raw) {
        const s = String(raw || '').trim().replace(/\/+$/, '');
        if (!s || !/^https?:\/\/[^/\s]+/i.test(s)) return '';
        try {
            const URLCtor = env.URL || win.URL;
            const parsed = new URLCtor(s);
            if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return '';
            return parsed.href.replace(/\/+$/, '');
        } catch (_) {
            return '';
        }
    }

    const origin = normalizeRelayUrl(win.location?.origin);
    const httpOk = Boolean(origin);
    state.relayApiUrl = origin;
    state.activeRelayUrl = origin;

    function primaryOrigin() {
        return normalizeRelayUrl(state.relayApiUrl);
    }

    function backupOrigin() {
        return normalizeRelayUrl(state.backupRelayUrl);
    }

    function hasRelayConfigured() {
        return Boolean(primaryOrigin() || backupOrigin());
    }

    function resolvedRelayBase() {
        return normalizeRelayUrl(state.activeRelayUrl) || primaryOrigin() || backupOrigin();
    }

    function nextOutgoingSeq(scope) {
        const key = String(scope || 'global');
        const cur = state.outgoingSeqByScope.get(key) || 0;
        const next = cur >= Number.MAX_SAFE_INTEGER ? Number.MAX_SAFE_INTEGER : cur + 1;
        state.outgoingSeqByScope.set(key, next);
        return next;
    }

    // ------------------------------------------------------------------ theme / i18n / helpers

    function log(text, level = 'info') {
        const box = $('logs-container');
        if (!box) return;
        const line = doc.createElement('div');
        line.className = 'log ' + level;
        line.textContent = `[${new Date().toLocaleTimeString()}] ${text}`;
        box.appendChild(line);
        while (box.childElementCount > 200) box.removeChild(box.firstChild);
        box.scrollTop = box.scrollHeight;
    }

    function setBtnLabel(id, text) {
        const node = $(id);
        if (!node) return;
        const label = node.querySelector?.('.btn-label');
        if (label) label.textContent = text;
        else node.textContent = text;
        if (node.hasAttribute?.('aria-label')) node.setAttribute('aria-label', text);
        node.title = text;
    }

    function resolveTheme() {
        if (state.themeMode === 'dark' || state.themeMode === 'light') return state.themeMode;
        try {
            if (typeof win.matchMedia === 'function' && win.matchMedia('(prefers-color-scheme: dark)').matches) {
                return 'dark';
            }
        } catch (_) {}
        return state.theme === 'dark' ? 'dark' : 'light';
    }

    function closePopovers() {
        $('chat-more-menu')?.classList.add('hidden');
        $('chat-more-btn')?.setAttribute('aria-expanded', 'false');
        $('composer-plus-menu')?.classList.add('hidden');
        $('composer-plus-btn')?.setAttribute('aria-expanded', 'false');
    }

    function openSettingsSubpage(page = 'hub') {
        const next = ['hub', 'appearance', 'privacy', 'network'].includes(page) ? page : 'hub';
        state.settingsSubpage = next;
        $('settings-hub')?.classList.toggle('hidden', next !== 'hub');
        doc.querySelectorAll('.settings-subpage').forEach((card) => {
            card.classList.toggle('hidden', card.dataset.subpage !== next);
        });
        const s = getStrings(state.lang);
        const header = $('settings-header-title');
        if (header) {
            header.textContent = next === 'appearance' ? s.appearanceGroupTitle
                : next === 'privacy' ? s.privacyGroupTitle
                : next === 'network' ? s.networkGroupTitle
                : s.settingsTitle;
        }
    }

    function openLightbox(src, caption = '', isProtected = false) {
        const modal = $('lightbox-modal');
        const img = $('lightbox-img');
        const cap = $('lightbox-caption');
        if (!modal || !img) return;
        img.src = src;
        img.alt = caption;
        img.draggable = !isProtected;
        img.oncontextmenu = isProtected ? (e) => e.preventDefault() : null;
        if (cap) cap.textContent = caption;
        modal.classList.remove('hidden');
    }

    function closeLightbox() {
        const modal = $('lightbox-modal');
        const img = $('lightbox-img');
        if (modal) modal.classList.add('hidden');
        if (img) img.removeAttribute('src');
    }

    function formatDateSeparator(timestamp) {
        const s = getStrings(state.lang);
        const d = new Date(timestamp);
        const now = new Date();
        const sameDay = (a, b) => a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
        if (sameDay(d, now)) return s.todayLabel || 'Today';
        const yesterday = new Date(now);
        yesterday.setDate(now.getDate() - 1);
        if (sameDay(d, yesterday)) return s.yesterdayLabel || 'Yesterday';
        try {
            return d.toLocaleDateString(state.lang === 'ar' ? 'ar' : 'en', { year: 'numeric', month: 'short', day: 'numeric' });
        } catch (_) {
            return d.toISOString().slice(0, 10);
        }
    }

    function switchNav(section) {
        const next = ['chats', 'identity', 'settings', 'logs'].includes(section) ? section : 'chats';
        state.activeNav = next;
        if (next === 'settings') openSettingsSubpage('hub');
        for (const key of ['chats', 'identity', 'settings', 'logs']) {
            const tab = $(`nav-tab-${key}`);
            if (tab) {
                const active = key === next;
                tab.classList.toggle('active', active);
                tab.setAttribute('aria-selected', active ? 'true' : 'false');
            }
        }
        if (next === 'logs') {
            doc.body?.classList?.add('mobile-logs-open');
            doc.body?.classList?.remove('mobile-chat-open');
            return;
        }
        doc.body?.classList?.remove('mobile-logs-open');
        if (next !== 'chats') {
            doc.body?.classList?.remove('mobile-chat-open');
        }
        for (const panelId of ['chats', 'identity', 'settings']) {
            $(`panel-${panelId}`)?.classList.toggle('active', panelId === next);
        }
    }

    function applyThemeAndLang() {
        const s = getStrings(state.lang);
        state.theme = resolveTheme();
        const root = doc.documentElement;
        if (root) {
            root.setAttribute('data-theme', state.theme);
            root.setAttribute('lang', state.lang);
            root.setAttribute('dir', s.dir);
            root.setAttribute('data-font-size', state.fontSize || 'default');
            root.setAttribute('data-system-font', state.useSystemFont ? 'true' : 'false');
        }
        if ($('nav-tab-chats-label')) $('nav-tab-chats-label').textContent = s.navChats;
        if ($('nav-tab-identity-label')) $('nav-tab-identity-label').textContent = s.navIdentity;
        if ($('nav-tab-settings-label')) $('nav-tab-settings-label').textContent = s.navSettings;
        if ($('nav-tab-logs-label')) $('nav-tab-logs-label').textContent = s.navLogs;
        setBtnLabel('mobile-back-btn', s.mobileBackBtn);
        setBtnLabel('theme-btn', state.theme === 'dark' ? s.themeLight : s.themeDark);
        if ($('lang-btn')) $('lang-btn').textContent = state.lang === 'ar' ? 'EN' : 'AR';
        setBtnLabel('panic-btn', s.wipe);
        if ($('chats-section-title')) $('chats-section-title').textContent = s.chatsTitle;
        setBtnLabel('new-group-btn', s.newGroupBtn);
        if ($('self-chat-btn')) {
            setBtnLabel('self-chat-btn', s.savedMessages);
            $('self-chat-btn').classList.toggle('hidden', !state.savedMessagesVisible);
        }
        if ($('chat-list-search')) $('chat-list-search').placeholder = s.chatSearchPlaceholder;
        setBtnLabel('chat-search-btn', s.inChatSearchBtn);
        if ($('in-chat-search-input')) $('in-chat-search-input').placeholder = s.inChatSearchPlaceholder;
        if ($('in-chat-search-close')) $('in-chat-search-close').textContent = s.close;
        if ($('welcome-title')) $('welcome-title').textContent = s.welcomeTitle || 'GhostKey Web Console';
        if ($('welcome-desc')) $('welcome-desc').textContent = s.welcomeDesc || '';
        if ($('welcome-quick-pair-btn')) $('welcome-quick-pair-btn').textContent = s.quickPairBtn;
        if ($('welcome-add-contact-btn')) $('welcome-add-contact-btn').textContent = s.addContactBtn || 'Add Contact';
        if ($('welcome-identity-btn')) $('welcome-identity-btn').textContent = s.viewIdentityBtn || 'View Identity';
        if ($('new-chat-modal-title')) $('new-chat-modal-title').textContent = s.newChatModalTitle || 'New Chat';
        if ($('new-chat-close')) $('new-chat-close').textContent = s.close;
        if ($('theme-mode-label')) $('theme-mode-label').textContent = s.themeModeLabel || 'Theme';
        const tmSelect = $('theme-mode-select');
        if (tmSelect && tmSelect.options.length >= 3) {
            tmSelect.options[0].textContent = s.themeSystem || 'System';
            tmSelect.options[1].textContent = s.themeLight;
            tmSelect.options[2].textContent = s.themeDark;
            tmSelect.value = state.themeMode;
        }
        if ($('hub-appearance-title')) $('hub-appearance-title').textContent = s.appearanceGroupTitle;
        if ($('hub-appearance-sub')) $('hub-appearance-sub').textContent = s.hubAppearanceSub || '';
        if ($('hub-privacy-title')) $('hub-privacy-title').textContent = s.hubPrivacyTitle || s.privacyGroupTitle;
        if ($('hub-privacy-sub')) $('hub-privacy-sub').textContent = s.hubPrivacySub || '';
        if ($('hub-network-title')) $('hub-network-title').textContent = s.networkGroupTitle;
        if ($('hub-network-sub')) $('hub-network-sub').textContent = s.hubNetworkSub || '';
        if ($('hub-backup-title')) $('hub-backup-title').textContent = s.hubBackupTitle || 'Crypto & Backup';
        if ($('hub-backup-sub')) $('hub-backup-sub').textContent = s.hubBackupSub || '';
        if ($('hub-about-title')) $('hub-about-title').textContent = s.hubAboutTitle || s.relayTrustBtn;
        if ($('hub-about-sub')) $('hub-about-sub').textContent = s.hubAboutSub || '';
        if ($('attach-btn')) $('attach-btn').textContent = s.attachFileItem || 'Attach file';
        if ($('schedule-btn')) $('schedule-btn').textContent = s.scheduleBtn;
        if ($('schedule-modal-title')) $('schedule-modal-title').textContent = s.scheduleModalTitle;
        if ($('schedule-delay-label')) $('schedule-delay-label').textContent = s.scheduleDelayLabel;
        if ($('schedule-ram-note')) $('schedule-ram-note').textContent = s.scheduleRamNote;
        if ($('schedule-confirm-btn')) $('schedule-confirm-btn').textContent = s.scheduleConfirmBtn;
        if ($('attachment-protected-text')) $('attachment-protected-text').textContent = s.mediaProtectedToggle;
        if ($('avatar-privacy-label')) $('avatar-privacy-label').textContent = s.avatarPrivacyLabel;
        if ($('avatar-privacy-hint')) $('avatar-privacy-hint').textContent = s.avatarPrivacyHint;
        const avSelect = $('avatar-privacy-select');
        if (avSelect && avSelect.options.length >= 2) {
            avSelect.options[0].textContent = s.avatarPrivacyAllVerified;
            avSelect.options[1].textContent = s.avatarPrivacyNobody;
            avSelect.value = state.avatarPrivacyMode;
        }
        if ($('appearance-group-title')) $('appearance-group-title').textContent = s.appearanceGroupTitle;
        if ($('font-size-label')) $('font-size-label').textContent = s.fontSizeLabel;
        const fsSelect = $('font-size-select');
        if (fsSelect && fsSelect.options.length >= 4) {
            fsSelect.options[0].textContent = s.fontSizeSmall;
            fsSelect.options[1].textContent = s.fontSizeDefault;
            fsSelect.options[2].textContent = s.fontSizeLarge;
            fsSelect.options[3].textContent = s.fontSizeExtraLarge;
            fsSelect.value = state.fontSize;
        }
        if ($('system-font-toggle')) $('system-font-toggle').checked = state.useSystemFont;
        if ($('system-font-title')) $('system-font-title').textContent = s.systemFontTitle;
        if ($('system-font-desc')) $('system-font-desc').textContent = s.systemFontDesc;
        if ($('quick-reactions-label')) $('quick-reactions-label').textContent = s.quickReactionsLabel;
        if ($('quick-reactions-apply-btn')) $('quick-reactions-apply-btn').textContent = s.quickReactionsApplyBtn;
        if ($('quick-reactions-reset-btn')) $('quick-reactions-reset-btn').textContent = s.quickReactionsResetBtn;
        if ($('saved-messages-toggle')) $('saved-messages-toggle').checked = state.savedMessagesVisible;
        if ($('saved-messages-title')) $('saved-messages-title').textContent = s.savedMessagesToggleTitle;
        if ($('saved-messages-desc')) $('saved-messages-desc').textContent = s.savedMessagesToggleDesc;
        if ($('network-group-title')) $('network-group-title').textContent = s.networkGroupTitle;
        if ($('backup-relay-explain')) $('backup-relay-explain').textContent = s.backupRelayExplainHint;
        if ($('unverified-dismiss-btn')) $('unverified-dismiss-btn').textContent = s.remindMeLaterBtn;
        if ($('folder-modal-title')) $('folder-modal-title').textContent = s.folderModalTitle;
        if ($('folder-name-label')) $('folder-name-label').textContent = s.folderNameLabel;
        if ($('folder-name-input')) $('folder-name-input').placeholder = s.folderNamePlaceholder;
        if ($('folder-chats-label')) $('folder-chats-label').textContent = s.folderSelectChats;
        if ($('folder-save-btn')) $('folder-save-btn').textContent = s.folderSaveBtn;
        if ($('folder-delete-btn')) $('folder-delete-btn').textContent = s.folderDeleteBtn;
        if ($('settings-title')) $('settings-title').textContent = s.privacyGroupTitle;
        if ($('allow-unverified-title')) $('allow-unverified-title').textContent = s.allowUnverifiedTitle;
        if ($('allow-unverified-description')) $('allow-unverified-description').textContent = s.allowUnverifiedDescription;
        if ($('message-requests-title')) $('message-requests-title').textContent = s.messageRequestsTitle;
        if ($('allow-unverified-messages')) $('allow-unverified-messages').checked = state.allowUnverifiedMessages;
        if ($('message-request-notice')) $('message-request-notice').textContent = s.unverifiedRequestNotice;
        if ($('message-request-accept')) $('message-request-accept').textContent = s.acceptBtn;
        if ($('message-request-decline')) $('message-request-decline').textContent = s.declineBtn;
        if ($('save-peer-btn')) $('save-peer-btn').textContent = s.savePeerBtn;
        if ($('quick-pair-btn')) $('quick-pair-btn').textContent = s.quickPairBtn;
        if ($('peer-key-input')) $('peer-key-input').placeholder = s.addPeerPlaceholder;
        if ($('pair-modal-title')) $('pair-modal-title').textContent = s.pairModalTitle;
        if ($('pair-tab-create')) $('pair-tab-create').textContent = s.pairTabCreate;
        if ($('pair-tab-redeem')) $('pair-tab-redeem').textContent = s.pairTabRedeem;
        if ($('pair-create-hint')) $('pair-create-hint').textContent = s.pairCreateHint;
        if ($('rv-generate-btn')) $('rv-generate-btn').textContent = s.pairGenerateBtn;
        if ($('pair-redeem-hint')) $('pair-redeem-hint').textContent = s.pairRedeemHint;
        if ($('rv-redeem-btn')) $('rv-redeem-btn').textContent = s.pairRedeemBtn;
        if ($('rv-input')) $('rv-input').placeholder = s.pairInputPlaceholder;
        renderContactRequests();
        renderMessageRequestInbox();
        if ($('identity-section-title')) $('identity-section-title').textContent = s.myIdentity;
        if ($('my-alias-input')) $('my-alias-input').placeholder = s.aliasPlaceholder;
        if ($('identity-qr-btn')) $('identity-qr-btn').textContent = s.identityQrBtn;
        if ($('copy-key-btn')) $('copy-key-btn').textContent = s.copyKey;
        if ($('copy-card-btn')) $('copy-card-btn').textContent = s.copyCard;
        if ($('new-identity-btn')) $('new-identity-btn').textContent = s.newIdentity;
        if ($('export-backup-btn')) $('export-backup-btn').textContent = s.exportBackup;
        if ($('import-backup-btn')) $('import-backup-btn').textContent = s.importBackup;
        if ($('message-input')) $('message-input').placeholder = s.msgPlaceholder;
        setBtnLabel('send-btn', s.sendBtn);
        setBtnLabel('ptt-btn', s.recBtn);
        if ($('poll-btn')) $('poll-btn').textContent = s.pollBtn;
        if ($('poll-modal-title')) $('poll-modal-title').textContent = s.pollModalTitle;
        if ($('poll-question-label')) $('poll-question-label').textContent = s.pollQuestion;
        if ($('poll-question')) $('poll-question').placeholder = s.pollQuestion;
        if ($('poll-add-option')) $('poll-add-option').textContent = s.pollAddOption;
        if ($('poll-create')) $('poll-create').textContent = s.pollCreate;
        if ($('poll-close')) $('poll-close').setAttribute('aria-label', s.pollClose);
        if ($('poll-cancel')) $('poll-cancel').textContent = s.cancel;
        if ($('poll-privacy-note')) $('poll-privacy-note').textContent = s.pollPrivacyNote;
        doc.querySelectorAll('.poll-option-input').forEach((input, index) => {
            input.placeholder = `${s.pollOptionPlaceholder} ${index + 1}`;
        });
        doc.querySelectorAll('.poll-option-remove').forEach((button) => {
            button.setAttribute('aria-label', s.pollOptionRemove);
            button.title = s.pollOptionRemove;
        });
        setBtnLabel('safety-btn', s.safetyCodeBtn);
        if ($('introduce-btn')) $('introduce-btn').textContent = s.introduceBtn;
        if ($('group-manage-btn')) $('group-manage-btn').textContent = s.groupInfoBtn;
        if ($('clear-both-btn')) $('clear-both-btn').textContent = s.clearBothBtn;
        if ($('logs-title')) $('logs-title').textContent = s.activityLog;
        if ($('broadcast-profile-btn')) $('broadcast-profile-btn').textContent = s.broadcastProfileBtn;
        if ($('privacy-btn')) {
            $('privacy-btn').textContent = state.privacyShield ? s.shieldOn : s.shieldOff;
            $('privacy-btn').classList.toggle('active', state.privacyShield);
        }
        if ($('privacy-veil-title')) $('privacy-veil-title').textContent = s.shieldTitle;
        if ($('privacy-veil-desc')) $('privacy-veil-desc').textContent = s.shieldDesc;
        if ($('relay-trust-btn')) $('relay-trust-btn').textContent = s.relayTrustBtn;
        if ($('e2ee-receipts-toggle')) $('e2ee-receipts-toggle').checked = state.e2eeReceiptsEnabled;
        if ($('e2ee-receipts-title')) $('e2ee-receipts-title').textContent = s.e2eeReceiptsTitle;
        if ($('e2ee-receipts-description')) $('e2ee-receipts-description').textContent = s.e2eeReceiptsDesc;
        if ($('relay-api-label')) $('relay-api-label').textContent = s.relayEndpointLabel;
        if ($('relay-api-input')) {
            $('relay-api-input').placeholder = s.relayEndpointPlaceholder || 'ghostkey://relay?... or http://...onion';
            if (doc.activeElement !== $('relay-api-input')) {
                $('relay-api-input').value = state.relayApiUrl || '';
            }
        }
        if ($('relay-api-apply-btn')) $('relay-api-apply-btn').textContent = s.relayEndpointApply;
        if ($('backup-relay-label')) $('backup-relay-label').textContent = s.backupRelayLabel;
        if ($('backup-relay-input') && doc.activeElement !== $('backup-relay-input')) {
            $('backup-relay-input').value = state.backupRelayUrl || '';
        }
        if ($('split-routing-toggle')) $('split-routing-toggle').checked = state.splitRoutingEnabled;
        if ($('split-routing-title')) $('split-routing-title').textContent = s.splitRoutingTitle;
        if ($('split-routing-description')) $('split-routing-description').textContent = s.splitRoutingDesc;
        if ($('untrusted-web-text')) $('untrusted-web-text').textContent = s.untrustedRelayWarning;
        if ($('untrusted-trust-btn')) $('untrusted-trust-btn').textContent = s.relayTrustBtn;
        if ($('untrusted-dismiss-btn')) {
            $('untrusted-dismiss-btn').setAttribute('aria-label', s.dismiss);
            $('untrusted-dismiss-btn').title = s.dismiss;
        }
        if ($('key-warning-text')) $('key-warning-text').textContent = s.keyChangedWarning;
        if ($('key-warning-verify-btn')) $('key-warning-verify-btn').textContent = s.verifySafetyBtn;
        if ($('key-warning-ack-btn')) $('key-warning-ack-btn').textContent = s.acknowledgeBtn;
        if ($('unverified-contact-text')) $('unverified-contact-text').textContent = s.unverifiedContactBanner;
        if ($('unverified-verify-btn')) $('unverified-verify-btn').textContent = s.verifySafetyBtn;
        if ($('safety-modal-title')) $('safety-modal-title').textContent = s.safetyModalTitle;
        if ($('safety-modal-hint')) $('safety-modal-hint').textContent = s.safetyHint;
        if ($('safety-verify-label')) $('safety-verify-label').textContent = s.markPeerVerifiedLabel;
        if ($('safety-close-x')) $('safety-close-x').textContent = s.close;
        if ($('relay-trust-title')) $('relay-trust-title').textContent = s.relayTrustModalTitle;
        if ($('relay-trust-hint')) $('relay-trust-hint').textContent = s.relayTrustHint;
        if ($('relay-trust-active-label')) $('relay-trust-active-label').textContent = s.relayActiveEndpointLabel;
        if ($('relay-trust-backup-label')) $('relay-trust-backup-label').textContent = s.relayBackupEndpointLabel;
        if ($('relay-trust-hash-label')) $('relay-trust-hash-label').textContent = s.relayBuildHashLabel;
        if ($('relay-trust-ram-label')) $('relay-trust-ram-label').textContent = s.relayRamOnlyLabel;
        if ($('relay-trust-webui-label')) $('relay-trust-webui-label').textContent = s.relayWebUiLabel;
        if ($('relay-trust-can-title')) $('relay-trust-can-title').textContent = s.relayCanSeeTitle;
        if ($('relay-trust-can-body')) $('relay-trust-can-body').textContent = s.relayCanSeeItems;
        if ($('relay-trust-cannot-title')) $('relay-trust-cannot-title').textContent = s.relayCannotSeeTitle;
        if ($('relay-trust-cannot-body')) $('relay-trust-cannot-body').textContent = s.relayCannotSeeItems;
        if ($('relay-trust-refresh-btn')) $('relay-trust-refresh-btn').textContent = s.refreshBtn;
        if ($('relay-trust-close-x')) $('relay-trust-close-x').textContent = s.close;
        renderUntrustedWebBanner();
        renderRelayTrustModal();
        renderFolderTabs();
        renderScheduledQueueBar();
        doc.body?.classList?.toggle('shield-active', state.privacyShield);
    }

    function renderUntrustedWebBanner() {
        const banner = $('untrusted-web-banner');
        if (!banner) return;
        const warn = !state.untrustedBannerDismissed && shouldWarnUntrustedWebHost(win.location);
        banner.classList.toggle('hidden', !warn);
    }

    function renderRelayTrustModal() {
        const s = getStrings(state.lang);
        const activeBase = resolvedRelayBase();
        const backupBase = backupOrigin();
        const info = state.relayInfo;
        if ($('relay-trust-active-val')) $('relay-trust-active-val').textContent = activeBase || '-';
        if ($('relay-trust-backup-val')) $('relay-trust-backup-val').textContent = backupBase || s.noneConfiguredValue;
        if ($('relay-trust-hash-val')) $('relay-trust-hash-val').textContent = info?.buildSha256 || s.unavailableValue;
        if ($('relay-trust-ram-val')) $('relay-trust-ram-val').textContent = info ? (info.ramOnly ? s.ramOnlyYesValue : s.ramOnlyNoValue) : '-';
        if ($('relay-trust-webui-val')) $('relay-trust-webui-val').textContent = info ? (info.webUiEnabled ? s.webUiEnabledValue : s.webUiDisabledValue) : '-';
    }

    async function refreshRelayInfo(targetBase = null) {
        const base = normalizeRelayUrl(targetBase) || resolvedRelayBase();
        if (!base) {
            state.relayInfo = null;
            renderRelayTrustModal();
            return null;
        }
        try {
            const r = await api('GET', '/api/v2/relay-info', { baseUrl: base });
            if (r.ok && r.json) {
                state.relayInfo = r.json;
                renderRelayTrustModal();
                return r.json;
            }
        } catch (_) {}
        renderRelayTrustModal();
        return null;
    }

    async function openRelayTrustModal() {
        renderRelayTrustModal();
        $('relay-trust-modal')?.classList.remove('hidden');
        await refreshRelayInfo();
    }

    function setStatus(status) {
        const dot = $('relay-dot');
        const text = $('relay-status-text');
        const hint = $('relay-hint');
        const brand = $('brand-title');
        const dotClass = status === 'CONNECTED' ? 'on' : status === 'CONNECTING' ? 'wait' : 'off';
        if (dot) dot.className = 'dot ' + dotClass;
        if (brand) brand.className = 'brand ' + (status === 'CONNECTED' ? 'connected' : status === 'CONNECTING' ? 'connecting' : 'offline');
        if (text) text.textContent = status === 'AUTH_FAILED' ? 'AUTH FAILED' : status;
        const hints = {
            CONNECTED: '',
            CONNECTING: 'Connecting to the relay...',
            OFFLINE: hasRelayConfigured() ? 'Not connected. Reconnecting automatically.' : 'Open this page from your relay or configure a Relay API Endpoint to connect.',
            AUTH_FAILED: 'The relay rejected this mailbox\'s access token and will not retry. Click New Identity.',
            WIPED: 'Keys, contacts, groups and messages were dropped from RAM.'
        };
        if (hint) hint.textContent = hints[status] || '';
    }

    function showPeerError(message) {
        const box = $('peer-error');
        if (!box) return;
        box.textContent = message || '';
        box.classList.toggle('hidden', !message);
    }

    function groupFingerprint(fp) {
        return (fp || '').match(/.{1,4}/g)?.join(' ') || '';
    }

    function renderAvatarNode(node, label, avatarBase64) {
        if (!node) return;
        node.textContent = '';
        if (avatarBase64 && isValidBase64(avatarBase64)) {
            const img = doc.createElement('img');
            img.alt = label || 'Avatar';
            img.src = `data:image/jpeg;base64,${avatarBase64}`;
            node.appendChild(img);
        } else {
            const initials = String(label || '?').trim().slice(0, 2).toUpperCase() || '?';
            node.textContent = initials;
        }
    }

    function revokeBlobUrls() {
        for (const url of state.blobUrls) {
            try { env.URL.revokeObjectURL(url); } catch (_) {}
        }
        state.blobUrls = [];
    }

    function activeChatId() {
        if (state.activeChat) return state.activeChat.id;
        return state.contacts[0]?.dropId || 'inbox';
    }

    function getActiveContact() {
        if (state.activeChat?.type === 'direct') {
            return state.contacts.find((c) => c.dropId === state.activeChat.id) || null;
        }
        if (state.activeChat?.type === 'request') {
            const request = state.contactRequests.find((r) => r.dropId === state.activeChat.id);
            return request ? { ...request, isMessageRequest: true } : null;
        }
        if (state.activeChat?.type === 'self' && state.identity) {
            return {
                dropId: state.identity.dropId,
                alias: getStrings(state.lang).savedMessages,
                fingerprint: state.identity.fingerprint,
                publicKeyArmored: state.identity.publicKeyArmored,
                isSelfChat: true
            };
        }
        return state.peer;
    }

    function getActiveGroup() {
        if (state.activeChat?.type === 'group') {
            return state.groups.find((g) => g.id === state.activeChat.id) || null;
        }
        return null;
    }

    function activeMessagesList(chatId = activeChatId()) {
        if (!state.messagesByChat.has(chatId)) state.messagesByChat.set(chatId, []);
        return state.messagesByChat.get(chatId);
    }

    function upsertMessage(chatId, msg) {
        const list = activeMessagesList(chatId);
        const idx = list.findIndex((m) => m.id === msg.id);
        if (idx >= 0) list[idx] = msg;
        else list.push(msg);
    }

    function findMessageByWireId(wireId) {
        if (!wireId) return null;
        for (const list of state.messagesByChat.values()) {
            const found = list.find((m) => m.payload?.msgId === wireId || m.id === wireId);
            if (found) return found;
        }
        return null;
    }

    // ------------------------------------------------------------------ rendering

    const renderCtx = {
        decodeBase64: (b64) => core.base64ToBytes(b64),
        createObjectUrl: (bytes, mime) => {
            const url = env.URL.createObjectURL(new env.Blob([bytes], { type: mime }));
            state.blobUrls.push(url);
            return url;
        },
        onToggleArmor: (id) => {
            const list = activeMessagesList();
            const msg = list.find((m) => m.id === id);
            if (msg) {
                msg.showArmor = !msg.showArmor;
                renderMessages(false);
            }
        },
        onReply: (msg) => {
            state.replyToMsg = msg;
            renderReplyBar();
            $('message-input')?.focus();
        },
        findMessageByWireId,
        hasGroup: (groupDropId) => state.groups.some((g) => g.groupDropId === groupDropId),
        onJoinGroupInvite: (payload) => joinGroupFromInvite(payload),
        onAcceptIntroduction: (payload) => acceptContactIntroduction(payload),
        getPollResults: (pollId) => getPollResults(activeMessagesList(), pollId),
        hasPendingPollVote: (pollId) => state.pendingPollVotes.has(`${activeChatId()}:${pollId}`),
        onPollVote: (pollId, optionId) => sendPollVote(pollId, optionId),
        getMessageReactions: (targetMsg) => getMessageReactions(activeMessagesList(), targetMsg),
        onReact: (targetMsg, emoji) => sendReaction(targetMsg, emoji),
        onOpenLightbox: (src, name, isProtected) => openLightbox(src, name, isProtected),
        strings: getStrings(state.lang)
    };

    function renderReplyBar() {
        const bar = $('reply-bar');
        if (!bar) return;
        const m = state.replyToMsg;
        if (!m) {
            bar.classList.add('hidden');
            return;
        }
        const s = getStrings(state.lang);
        const author = m.isOutgoing ? 'You' : (m.payload?.senderAlias || 'Peer');
        $('reply-preview-author').textContent = `${s.replyingTo} ${author}`;
        $('reply-preview-text').textContent = summarizePayload(m.payload);
        bar.classList.remove('hidden');
    }

    function renderMessages(forceScroll) {
        const container = $('messages-container');
        if (!container) return;
        const atBottom = container.scrollHeight - container.scrollTop - container.clientHeight < 80;
        revokeBlobUrls();
        container.textContent = '';

        const list = activeMessagesList();
        const visibleMessages = list.filter((msg) => !isAuxiliaryPayload(msg.payload));
        const query = state.inChatSearchOpen ? state.inChatSearchQuery.trim().toLowerCase() : '';
        const filteredMessages = query
            ? visibleMessages.filter((msg) => summarizePayload(msg.payload).toLowerCase().includes(query) ||
                (msg.payload?.text && msg.payload.text.toLowerCase().includes(query)))
            : visibleMessages;

        if ($('in-chat-search-count')) {
            $('in-chat-search-count').textContent = query ? `${filteredMessages.length}/${visibleMessages.length}` : String(visibleMessages.length);
        }

        const welcomeEl = $('chat-welcome-state');
        if (welcomeEl) welcomeEl.classList.toggle('hidden', Boolean(state.activeChat));
        if (filteredMessages.length === 0) {
            const empty = doc.createElement('div');
            empty.className = 'empty';
            empty.textContent = query ? getStrings(state.lang).noSearchMatches : getStrings(state.lang).emptyStream;
            container.appendChild(empty);
            return;
        }
        renderCtx.strings = getStrings(state.lang);
        renderCtx.quickReactions = state.quickReactions;
        let lastDateKey = '';
        for (const msg of filteredMessages) {
            const d = new Date(msg.timestamp || Date.now());
            const dateKey = `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}`;
            if (dateKey !== lastDateKey) {
                lastDateKey = dateKey;
                const sep = doc.createElement('div');
                sep.className = 'date-separator';
                sep.textContent = formatDateSeparator(msg.timestamp || Date.now());
                container.appendChild(sep);
            }
            container.appendChild(renderBubble(doc, msg, renderCtx));
        }
        if (forceScroll || atBottom) container.scrollTop = container.scrollHeight;
    }

    function renderIdentity() {
        const id = state.identity;
        $('my-fingerprint').textContent = id ? groupFingerprint(id.fingerprint) : 'No keys in this tab.';
        $('my-dropid').textContent = id ? id.dropId : '-';
        $('my-pubkey').value = id ? id.publicKeyArmored : '';
        if ($('my-alias-input')) $('my-alias-input').value = state.userAlias || '';
        const label = state.userAlias || 'GK';
        renderAvatarNode($('my-avatar-preview'), label, state.myAvatarBase64);
        renderAvatarNode($('nav-avatar-badge'), label, state.myAvatarBase64);
    }

    function acceptContactRequest(dropId) {
        const idx = state.contactRequests.findIndex((r) => r.dropId === dropId);
        if (idx < 0) return;
        const [req] = state.contactRequests.splice(idx, 1);
        void sendContactPolicy(req, 'accepted');
        const keyChanged = registerContact({
            dropId: req.dropId,
            alias: req.alias,
            publicKeyArmored: req.publicKeyArmored,
            fingerprint: req.fingerprint
        });
        const saved = state.contacts.find((c) => c.dropId === req.dropId);
        if (saved) {
            saved.outgoingRequestPending = false;
            saved.remoteAllowsUnverifiedMessages = false;
        }
        if (saved && req.avatarBase64 && isValidBase64(req.avatarBase64)) {
            saved.avatarBase64 = req.avatarBase64;
            saved.avatarHash = req.avatarHash || null;
        }
        renderContactRequests();
        renderMessageRequestInbox();
        selectChat('direct', req.dropId);
        if (state.identity && (state.userAlias || (state.myAvatarBase64 && state.avatarPrivacyMode !== 'nobody' && saved?.verified))) {
            const profileBytes = core.buildProfileUpdate({
                profileAlias: state.userAlias || undefined,
                avatarBase64: (state.avatarPrivacyMode !== 'nobody' && saved?.verified) ? (state.myAvatarBase64 || undefined) : undefined,
                avatarHash: (state.avatarPrivacyMode !== 'nobody' && saved?.verified) ? (state.myAvatarHash || undefined) : undefined,
                senderAlias: state.userAlias || undefined,
                to: saved?.dropId,
                seq: nextOutgoingSeq(saved?.dropId)
            });
            queueSend(() => encryptAndPostDirect(saved, profileBytes)).catch(() => {});
        }
        log(`[PAIR] Accepted contact request from ${req.alias}${keyChanged ? ' (key changed!)' : ''}.`, keyChanged ? 'warn' : 'success');
    }

    function declineContactRequest(dropId) {
        const idx = state.contactRequests.findIndex((r) => r.dropId === dropId);
        if (idx < 0) return;
        const [removed] = state.contactRequests.splice(idx, 1);
        void sendContactPolicy(removed, 'deny');
        state.messagesByChat.delete(dropId);
        state.unreadByChat.delete(dropId);
        if (state.activeChat?.type === 'request' && state.activeChat.id === dropId) {
            state.activeChat = null;
            state.peer = state.contacts[0] || null;
        }
        renderContactRequests();
        renderMessageRequestInbox();
        renderPeerAndHeader();
        renderMessages(true);
        log(`[PAIR] Declined contact request from ${removed.alias}.`, 'warn');
    }

    function buildRequestCard(req, titleText, subtitleText, strings) {
        const card = doc.createElement('div');
        card.className = 'request-card';

        const meta = doc.createElement('div');
        meta.className = 'request-meta';
        const name = doc.createElement('span');
        name.className = 'request-name';
        name.textContent = titleText;
        const sub = doc.createElement('span');
        sub.className = 'request-fp';
        sub.textContent = subtitleText;
        meta.append(name, sub);

        const row = doc.createElement('div');
        row.className = 'row compact';
        const openBtn = doc.createElement('button');
        openBtn.type = 'button';
        openBtn.className = 'btn small ghost flex1';
        openBtn.textContent = strings.openRequest;
        openBtn.addEventListener('click', () => selectChat('request', req.dropId));

        const acceptBtn = doc.createElement('button');
        acceptBtn.type = 'button';
        acceptBtn.className = 'btn small flex1 req-accept-btn';
        acceptBtn.textContent = strings.acceptBtn;
        acceptBtn.addEventListener('click', () => acceptContactRequest(req.dropId));

        const declineBtn = doc.createElement('button');
        declineBtn.type = 'button';
        declineBtn.className = 'btn small ghost flex1 req-decline-btn';
        declineBtn.textContent = strings.declineBtn;
        declineBtn.addEventListener('click', () => declineContactRequest(req.dropId));

        row.append(openBtn, acceptBtn, declineBtn);
        card.append(meta, row);
        return card;
    }

    function renderContactRequests() {
        const box = $('contact-requests-banner');
        if (!box) return;
        box.textContent = '';
        if (!state.contactRequests || state.contactRequests.length === 0) {
            box.classList.add('hidden');
            renderMessageRequestInbox();
            return;
        }
        const s = getStrings(state.lang);
        box.classList.remove('hidden');
        for (const req of state.contactRequests) {
            box.appendChild(buildRequestCard(
                req,
                `${s.requestsHeader}: ${req.alias}`,
                groupFingerprint(req.fingerprint.slice(0, 12)),
                s
            ));
        }
        renderMessageRequestInbox();
    }

    function renderMessageRequestInbox() {
        const box = $('message-requests-list');
        if (!box) return;
        box.textContent = '';
        const strings = getStrings(state.lang);
        if ($('message-requests-title')) {
            $('message-requests-title').textContent = `${strings.messageRequestsTitle} (${state.contactRequests.length})`;
        }
        if (state.contactRequests.length === 0) {
            const empty = doc.createElement('div');
            empty.className = 'hint';
            empty.textContent = strings.noMessageRequests;
            box.appendChild(empty);
            return;
        }
        for (const request of state.contactRequests) {
            const messages = state.messagesByChat.get(request.dropId) || [];
            const latest = [...messages].reverse().find((message) => !message.isOutgoing);
            const subtitle = latest ? summarizePayload(latest.payload) : groupFingerprint(request.fingerprint.slice(0, 12));
            box.appendChild(buildRequestCard(request, request.alias, subtitle, strings));
        }
    }

    function isAuxiliaryPayload(payload) {
        return payload?.type === 'poll_vote' || payload?.type === 'reaction' || payload?.type === 'receipt';
    }

    function chatPreview(messages, fallback) {
        const last = [...messages].reverse().find((message) => !isAuxiliaryPayload(message.payload));
        if (!last) return fallback;
        return last.payload ? summarizePayload(last.payload) : (last.fallbackText || fallback);
    }

    function renderFolderTabs() {
        const box = $('chat-folder-tabs');
        if (!box) return;
        box.textContent = '';
        const s = getStrings(state.lang);
        const tabs = [
            { id: 'all', label: s.folderAll },
            { id: 'unread', label: s.folderUnread || 'Unread' },
            { id: 'direct', label: s.folderDirect },
            { id: 'groups', label: s.folderGroups },
            ...state.chatFolders.map((f) => ({ id: f.id, label: f.name, custom: f }))
        ];
        if (!tabs.some((t) => t.id === state.activeFolder)) {
            state.activeFolder = 'all';
        }
        for (const tab of tabs) {
            const btn = doc.createElement('button');
            btn.type = 'button';
            btn.className = 'folder-pill' + (state.activeFolder === tab.id ? ' active' : '');
            btn.textContent = tab.label;
            btn.addEventListener('click', () => {
                state.activeFolder = tab.id;
                renderFolderTabs();
                renderChatList();
            });
            if (tab.custom) {
                btn.title = tab.label;
                btn.addEventListener('contextmenu', (e) => {
                    e.preventDefault();
                    openFolderModal(tab.custom);
                });
            }
            box.appendChild(btn);
        }
        if (state.chatFolders.length < 12) {
            const addBtn = doc.createElement('button');
            addBtn.type = 'button';
            addBtn.className = 'folder-pill';
            addBtn.textContent = s.folderNewBtn;
            addBtn.addEventListener('click', () => openFolderModal(null));
            box.appendChild(addBtn);
        }
    }

    function openFolderModal(folder) {
        state.editingFolderId = folder ? folder.id : null;
        if ($('folder-name-input')) $('folder-name-input').value = folder ? folder.name : '';
        if ($('folder-delete-btn')) $('folder-delete-btn').classList.toggle('hidden', !folder);
        const list = $('folder-chats-list');
        if (list) {
            list.textContent = '';
            const selected = new Set(folder ? folder.chatIds : []);
            const entries = [
                ...state.contacts.map((c) => ({ id: c.dropId, label: c.alias })),
                ...state.groups.map((g) => ({ id: g.id, label: `# ${g.name}` }))
            ];
            for (const entry of entries) {
                const row = doc.createElement('label');
                row.className = 'check-item';
                const cb = doc.createElement('input');
                cb.type = 'checkbox';
                cb.value = entry.id;
                cb.checked = selected.has(entry.id);
                const span = doc.createElement('span');
                span.textContent = entry.label;
                row.append(cb, span);
                list.appendChild(row);
            }
        }
        $('folder-modal')?.classList.remove('hidden');
    }

    function submitFolderModal(event) {
        event.preventDefault();
        const name = ($('folder-name-input')?.value || '').trim().slice(0, 24);
        if (!name) return;
        const chatIds = Array.from(doc.querySelectorAll('#folder-chats-list input[type="checkbox"]:checked'))
            .map((cb) => cb.value);
        if (state.editingFolderId) {
            state.chatFolders = state.chatFolders.map((f) =>
                f.id === state.editingFolderId ? { ...f, name, chatIds } : f
            );
        } else if (state.chatFolders.length < 12) {
            state.chatFolders.push({ id: `folder-${Date.now()}-${Math.random().toString(36).slice(2, 6)}`, name, chatIds });
        }
        $('folder-modal')?.classList.add('hidden');
        renderFolderTabs();
        renderChatList();
    }

    function renderChatList() {
        const listEl = $('chat-list');
        if (!listEl) return;
        listEl.textContent = '';
        const activeId = activeChatId();
        const searchQ = (state.chatListSearch || '').trim().toLowerCase();
        const customFolder = state.chatFolders.find((f) => f.id === state.activeFolder) || null;
        const showContacts = state.activeFolder === 'all' || state.activeFolder === 'unread' || state.activeFolder === 'direct' || Boolean(customFolder);
        const showGroups = state.activeFolder === 'all' || state.activeFolder === 'unread' || state.activeFolder === 'groups' || Boolean(customFolder);

        let totalUnread = 0;
        for (const c of state.contacts) totalUnread += (state.unreadByChat.get(c.dropId) || 0);
        for (const g of state.groups) totalUnread += (state.unreadByChat.get(g.id) || 0);
        const navBadge = $('nav-chats-badge');
        if (navBadge) {
            navBadge.textContent = totalUnread > 99 ? '99+' : String(totalUnread);
            navBadge.classList.toggle('hidden', totalUnread <= 0);
        }

        if (showContacts) for (const c of state.contacts) {
            if (state.activeFolder === 'unread' && (state.unreadByChat.get(c.dropId) || 0) <= 0) continue;
            if (customFolder && !customFolder.chatIds.includes(c.dropId)) continue;
            if (searchQ && !c.alias.toLowerCase().includes(searchQ)) continue;
            const item = doc.createElement('button');
            item.type = 'button';
            item.className = 'chat-item' + (state.activeChat?.type === 'direct' && activeId === c.dropId ? ' active' : '');
            const av = doc.createElement('div');
            av.className = 'avatar';
            renderAvatarNode(av, c.alias, c.avatarBase64);
            item.appendChild(av);

            const body = doc.createElement('div');
            body.className = 'chat-item-body';
            const title = doc.createElement('div');
            title.className = 'chat-item-title';
            const name = doc.createElement('span');
            name.textContent = c.keyChangedWarning ? `! ${c.alias}` : c.alias;
            title.appendChild(name);
            if (c.keyChangedWarning) {
                const warnBadge = doc.createElement('span');
                warnBadge.className = 'key-changed-badge';
                warnBadge.textContent = '!';
                warnBadge.title = getStrings(state.lang).keyChangedWarning;
                title.appendChild(warnBadge);
            } else if (c.verified) {
                const verBadge = doc.createElement('span');
                verBadge.className = 'verified-contact-badge';
                verBadge.textContent = getStrings(state.lang).verifiedBadge;
                title.appendChild(verBadge);
            }
            if (c.outgoingRequestPending) {
                const pending = doc.createElement('span');
                pending.className = 'unverified-request-badge';
                pending.textContent = getStrings(state.lang).unverifiedRequestBadge;
                title.appendChild(pending);
            }
            const sub = doc.createElement('div');
            sub.className = 'chat-item-sub';
            const msgs = activeMessagesList(c.dropId);
            sub.textContent = chatPreview(msgs, `${c.fingerprint.slice(0, 8)}...`);
            body.appendChild(title);
            body.appendChild(sub);
            item.appendChild(body);

            const unread = state.unreadByChat.get(c.dropId) || 0;
            if (unread > 0) {
                const badge = doc.createElement('span');
                badge.className = 'unread-badge';
                badge.textContent = String(unread);
                item.appendChild(badge);
            }
            item.addEventListener('click', () => selectChat('direct', c.dropId));
            listEl.appendChild(item);
        }

        if (showGroups) for (const g of state.groups) {
            if (state.activeFolder === 'unread' && (state.unreadByChat.get(g.id) || 0) <= 0) continue;
            if (customFolder && !customFolder.chatIds.includes(g.id)) continue;
            if (searchQ && !g.name.toLowerCase().includes(searchQ)) continue;
            const item = doc.createElement('button');
            item.type = 'button';
            item.className = 'chat-item' + (state.activeChat?.type === 'group' && activeId === g.id ? ' active' : '');
            const av = doc.createElement('div');
            av.className = 'avatar';
            renderAvatarNode(av, g.name, null);
            item.appendChild(av);

            const body = doc.createElement('div');
            body.className = 'chat-item-body';
            const title = doc.createElement('div');
            title.className = 'chat-item-title';
            title.textContent = `# ${g.name}`;
            const sub = doc.createElement('div');
            sub.className = 'chat-item-sub';
            const msgs = activeMessagesList(g.id);
            sub.textContent = chatPreview(msgs, `${g.members.length} members · AES-GCM`);
            body.appendChild(title);
            body.appendChild(sub);
            item.appendChild(body);

            const unread = state.unreadByChat.get(g.id) || 0;
            if (unread > 0) {
                const badge = doc.createElement('span');
                badge.className = 'unread-badge';
                badge.textContent = String(unread);
                item.appendChild(badge);
            }
            item.addEventListener('click', () => selectChat('group', g.id));
            listEl.appendChild(item);
        }
    }

    function renderPeerAndHeader() {
        const s = getStrings(state.lang);
        const box = $('peer-summary');
        const activeContact = getActiveContact();
        const activeGroup = getActiveGroup();
        const isSelfChat = state.activeChat?.type === 'self';
        const isRequest = state.activeChat?.type === 'request' &&
            state.contactRequests.some((request) => request.dropId === state.activeChat.id);
        const isOutgoingRequest = !isRequest && Boolean(activeContact?.outgoingRequestPending);

        state.peer = activeContact || state.contacts[0] || null;
        $('message-request-actions')?.classList.toggle('hidden', !isRequest);
        if ($('message-request-notice')) $('message-request-notice').textContent = s.unverifiedRequestNotice;
        const composerDisabled = (isRequest && !state.allowUnverifiedMessages) ||
            (isOutgoingRequest && !activeContact?.remoteAllowsUnverifiedMessages);
        for (const id of ['message-input', 'send-btn', 'attach-btn', 'media-file-input', 'ptt-btn']) {
            const control = $(id);
            if (control) control.disabled = composerDisabled;
        }
        if ($('poll-btn')) $('poll-btn').disabled = composerDisabled || isRequest || isOutgoingRequest;

        if (!state.peer && !activeGroup) {
            if (box) {
                box.className = 'peer-summary none';
                box.textContent = s.noPeerYet;
            }
            $('chat-title').textContent = s.encryptedChat;
            if ($('chat-subtitle')) $('chat-subtitle').textContent = s.chatSubtitleDirect;
            renderAvatarNode($('chat-avatar'), '?', null);
            $('key-warning-banner')?.classList.add('hidden');
            $('unverified-contact-banner')?.classList.add('hidden');
            $('introduce-btn')?.classList.add('hidden');
            $('group-manage-btn')?.classList.add('hidden');
            $('clear-both-btn')?.classList.add('hidden');
            $('safety-btn')?.classList.remove('hidden');
        } else if (activeGroup) {
            if (box) {
                box.className = 'peer-summary ok';
                box.textContent = `Group ${activeGroup.name} · ${activeGroup.groupDropId.slice(0, 8)}...`;
            }
            $('chat-title').textContent = activeGroup.name;
            if ($('chat-subtitle')) $('chat-subtitle').textContent = `${s.chatSubtitleGroup} · ${activeGroup.members.length} members`;
            renderAvatarNode($('chat-avatar'), activeGroup.name, null);
            $('key-warning-banner')?.classList.add('hidden');
            $('unverified-contact-banner')?.classList.add('hidden');
            $('introduce-btn')?.classList.add('hidden');
            $('group-manage-btn')?.classList.remove('hidden');
            $('clear-both-btn')?.classList.add('hidden');
            $('safety-btn')?.classList.add('hidden');
        } else if (activeContact) {
            if (box) {
                box.className = activeContact.dropId ? 'peer-summary ok' : 'peer-summary none';
                box.textContent = activeContact.dropId
                    ? `${activeContact.alias} (${groupFingerprint(activeContact.fingerprint).slice(0, 19)}...) · Drop-ID ${activeContact.dropId.slice(0, 8)}...`
                    : 'This key has no Drop-ID, so you cannot send to it.';
            }
            $('chat-title').textContent = isSelfChat ? s.savedMessages : (activeContact.alias || `Chat ${activeContact.fingerprint.slice(0, 8)}`);
            if ($('chat-subtitle')) {
                $('chat-subtitle').textContent = isSelfChat ? s.savedMessagesSubtitle :
                    isRequest ? s.unverifiedRequestNotice :
                    isOutgoingRequest ? s.waitingForContactAcceptance : s.chatSubtitleDirect;
            }
            renderAvatarNode($('chat-avatar'), activeContact.alias, activeContact.avatarBase64);
            const isDirectAccepted = !isRequest && !isSelfChat && !isOutgoingRequest;
            const verifyDismissed = state.dismissedVerifyBannerIds.has(activeContact.dropId);
            $('key-warning-banner')?.classList.toggle('hidden', isRequest || isSelfChat || !activeContact.keyChangedWarning);
            $('unverified-contact-banner')?.classList.toggle('hidden', !isDirectAccepted || Boolean(activeContact.verified) || Boolean(activeContact.keyChangedWarning) || verifyDismissed);
            $('introduce-btn')?.classList.toggle('hidden', isRequest || isOutgoingRequest || isSelfChat || state.contacts.length < 2);
            $('group-manage-btn')?.classList.add('hidden');
            $('clear-both-btn')?.classList.toggle('hidden', isRequest || isSelfChat);
            $('safety-btn')?.classList.toggle('hidden', isSelfChat);
        }
        renderChatList();
    }

    function selectChat(type, id) {
        state.activeChat = { type, id };
        state.unreadByChat.set(id, 0);
        state.replyToMsg = null;
        state.inChatSearchOpen = false;
        state.inChatSearchQuery = '';
        $('in-chat-search-bar')?.classList.add('hidden');
        if ($('in-chat-search-input')) $('in-chat-search-input').value = '';
        doc.body?.classList?.add('mobile-chat-open');
        doc.body?.classList?.remove('mobile-logs-open');
        renderReplyBar();
        renderPeerAndHeader();
        renderScheduledQueueBar();
        renderMessages(true);
    }

    function openSelfChat() {
        if (!state.identity) {
            log('Generate an identity before opening Saved Messages.', 'error');
            return;
        }
        selectChat('self', state.identity.dropId);
    }

    // ------------------------------------------------------------------ relay API

    async function api(method, path, { body, token, baseUrl } = {}) {
        const headers = {};
        if (body !== undefined) headers['Content-Type'] = 'application/json';
        if (token) headers['X-Mailbox-Token'] = token;
        const payload = body === undefined ? undefined : JSON.stringify(body);
        const primaryTarget = baseUrl ? normalizeRelayUrl(baseUrl) : resolvedRelayBase();
        if (!primaryTarget) throw new Error('No relay endpoint configured');

        const doFetch = async (targetBase) => {
            const res = await fetchFn(targetBase + path, { method, headers, body: payload });
            let json = null;
            try { json = await res.json(); } catch (_) {}
            return { status: res.status, ok: res.ok, json, baseUrl: targetBase };
        };

        try {
            const first = await doFetch(primaryTarget);
            if (!baseUrl && first.status >= 500) {
                const p = primaryOrigin();
                const b = backupOrigin();
                const alt = primaryTarget === p ? b : p;
                if (alt && alt !== primaryTarget) {
                    try {
                        const fallbackRes = await doFetch(alt);
                        if (fallbackRes.ok || fallbackRes.status < 500) {
                            state.activeRelayUrl = alt;
                            renderRelayTrustModal();
                            log(`[RELAY] Failed over HTTP request to backup relay (${alt}).`, 'warn');
                            return fallbackRes;
                        }
                    } catch (_) {}
                }
            }
            return first;
        } catch (err) {
            if (!baseUrl) {
                const p = primaryOrigin();
                const b = backupOrigin();
                const alt = primaryTarget === p ? b : p;
                if (alt && alt !== primaryTarget) {
                    const fallbackRes = await doFetch(alt);
                    state.activeRelayUrl = alt;
                    renderRelayTrustModal();
                    log(`[RELAY] Failed over HTTP request to backup relay (${alt}).`, 'warn');
                    return fallbackRes;
                }
            }
            throw err;
        }
    }

    function tokenForDropId(dropId) {
        if (state.identity && state.identity.dropId === dropId) return state.identity.readToken;
        const g = state.groups.find((x) => x.groupDropId === dropId);
        return g ? g.groupReadToken : null;
    }

    function ackMessages(ids, dropId = state.identity?.dropId, sourceOrigin = null) {
        if (!dropId || !ids || ids.length === 0) return;
        const token = tokenForDropId(dropId);
        if (!token) return;
        const ws = state.ws;
        const normalizedSource = normalizeRelayUrl(sourceOrigin);
        if (ws && state.confirmed && ws.readyState === 1 && (!normalizedSource || normalizedSource === resolvedRelayBase())) {
            try {
                ws.send(JSON.stringify({ type: 'ACK', dropId, messageIds: ids }));
                return;
            } catch (_) {}
        }
        api('POST', '/api/v2/ack', {
            body: { dropId, messageIds: ids },
            token,
            baseUrl: normalizedSource || undefined
        }).catch(() => {});
    }

    // ------------------------------------------------------------------ incoming

    function flagContactKeyChanged(dropId, reason = '') {
        const contact = state.contacts.find((c) => c.dropId === dropId);
        if (!contact) return false;
        contact.keyChangedWarning = true;
        contact.verified = false;
        renderPeerAndHeader();
        if (reason) log(`[SECURITY] Key mismatch for ${contact.alias}: ${reason}`, 'warn');
        return true;
    }

    function clearKeyChangedWarning(dropId) {
        const contact = state.contacts.find((c) => c.dropId === dropId);
        if (!contact) return;
        contact.keyChangedWarning = false;
        renderPeerAndHeader();
    }

    function setContactVerified(dropId, verified) {
        const contact = state.contacts.find((c) => c.dropId === dropId);
        if (!contact) return;
        const wasVerified = Boolean(contact.verified);
        contact.verified = Boolean(verified);
        if (contact.verified) contact.keyChangedWarning = false;
        renderPeerAndHeader();
        if (state.identity && !contact.isSelfChat && contact.dropId) {
            if (contact.verified && !wasVerified && state.avatarPrivacyMode === 'all_verified' && (state.myAvatarBase64 || state.userAlias)) {
                const bytes = core.buildProfileUpdate({
                    profileAlias: state.userAlias || undefined,
                    avatarBase64: state.myAvatarBase64 || undefined,
                    avatarHash: state.myAvatarHash || undefined,
                    senderAlias: state.userAlias || undefined,
                    to: contact.dropId,
                    seq: nextOutgoingSeq(contact.dropId)
                });
                queueSend(() => encryptAndPostDirect(contact, bytes)).catch(() => {});
            } else if (!contact.verified && wasVerified && state.myAvatarBase64) {
                const bytes = core.buildProfileUpdate({
                    profileAlias: state.userAlias || undefined,
                    avatarClear: true,
                    senderAlias: state.userAlias || undefined,
                    to: contact.dropId,
                    seq: nextOutgoingSeq(contact.dropId)
                });
                queueSend(() => encryptAndPostDirect(contact, bytes)).catch(() => {});
            }
        }
    }

    function registerContact(parsed, extra = {}) {
        const existingIdx = state.contacts.findIndex((c) => c.dropId === parsed.dropId);
        let keyChanged = false;
        if (existingIdx >= 0) {
            const old = state.contacts[existingIdx];
            keyChanged = old.fingerprint !== parsed.fingerprint;
            state.contacts[existingIdx] = {
                ...old,
                alias: extra.keepOldAlias ? old.alias : (parsed.alias || old.alias),
                publicKeyArmored: parsed.publicKeyArmored,
                fingerprint: parsed.fingerprint,
                verified: keyChanged ? false : Boolean(old.verified || extra.verified),
                keyChangedWarning: old.keyChangedWarning || keyChanged,
                outgoingRequestPending: keyChanged ? false : Boolean(old.outgoingRequestPending),
                remoteAllowsUnverifiedMessages: keyChanged ? false : Boolean(old.remoteAllowsUnverifiedMessages)
            };
        } else {
            state.contacts.push({
                dropId: parsed.dropId,
                alias: parsed.alias || `Peer ${parsed.fingerprint.slice(0, 6)}`,
                publicKeyArmored: parsed.publicKeyArmored,
                fingerprint: parsed.fingerprint,
                addedAt: Date.now(),
                verified: Boolean(extra.verified),
                keyChangedWarning: false,
                outgoingRequestPending: false,
                remoteAllowsUnverifiedMessages: false,
                avatarBase64: null,
                avatarHash: null
            });
        }
        return keyChanged;
    }

    function enqueueIncoming(record, sourceDropId, sourceOrigin = null) {
        const identity = state.identity;
        const next = state.incomingChain.then(() => {
            if (state.identity === identity) return handleIncoming(record, sourceDropId, sourceOrigin);
        });
        state.incomingChain = next.catch((error) => {
            log(`[RECV] Incoming queue failed: ${error.message}`, 'error');
        });
        return state.incomingChain;
    }

    async function handleIncoming(record, sourceDropId, sourceOrigin = null) {
        const identity = state.identity;
        if (!identity || !record || typeof record.id !== 'string' || typeof record.ciphertext !== 'string') return;
        const mailboxDropId = sourceDropId || identity.dropId;
        if (mailboxDropId === identity.dropId && [...state.messagesByChat.values()].some((messages) =>
            messages.some((message) => message.isOutgoing && message.ciphertext === record.ciphertext)
        )) {
            state.seen.set(record.id, 'done');
            ackMessages([record.id], mailboxDropId, sourceOrigin);
            return;
        }

        const prior = state.seen.get(record.id);
        if (prior === 'done') { ackMessages([record.id], mailboxDropId, sourceOrigin); return; }
        if (prior === 'pending') return;
        if (state.seen.size > 5000) {
            const first = state.seen.keys().next().value;
            state.seen.delete(first);
        }
        state.seen.set(record.id, 'pending');

        try {
            const requestKeys = state.allowUnverifiedMessages
                ? state.contactRequests.map((request) => request.publicKeyArmored)
                : [];
            const groupMemberKeys = state.groups.flatMap((g) => (g.members || []).map((m) => m.publicKeyArmored));
            const candidateKeys = [...state.contacts.map((c) => c.publicKeyArmored), ...groupMemberKeys, ...requestKeys].filter(Boolean);
            const result = await core.decryptVerified(record.ciphertext, identity.privateKeyArmored, candidateKeys);
            if (state.identity !== identity) return;
            const plainBytes = result.bytes;
            const signatureStatus = result.signatureStatus;
            const signerFingerprint = result.signerFingerprint;

            const payload = await core.parseWireAsync(plainBytes);
            if (state.identity !== identity) return;

            if (payload && payload.type === 'contact_request') {
                if (payload.to && payload.to !== identity.dropId) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    log('[SECURITY] Rejected contact request addressed to a different recipient.', 'warn');
                    return;
                }
                const nowReq = Date.now();
                if (typeof payload.ts !== 'number' || !Number.isFinite(payload.ts) ||
                    payload.ts < nowReq - (86400 + 900) * 1000 || payload.ts > nowReq + 900_000) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    log('[REPLAY WARNING] Rejected contact request outside timestamp window.', 'warn');
                    return;
                }
                if (payload.nonce && state.seenNonces.has(payload.nonce)) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                let verifiedPeer = null;
                try {
                    const embedded = await core.parsePeerKey(payload.key);
                    if (embedded.dropId === payload.dropId && embedded.fingerprint === payload.fp) {
                        const reqCheck = await core.decryptVerified(record.ciphertext, identity.privateKeyArmored, [embedded.publicKeyArmored]);
                        if (reqCheck.signatureStatus === 'VERIFIED' && reqCheck.signerFingerprint === embedded.fingerprint) {
                            verifiedPeer = embedded;
                        }
                    }
                } catch (_) {
                    verifiedPeer = null;
                }
                if (state.identity !== identity) return;
                state.seen.set(record.id, 'done');
                if (!verifiedPeer || verifiedPeer.dropId === identity.dropId) {
                    log('[SECURITY] Rejected invalid or forged contact request.', 'warn');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                const existing = state.contacts.find((c) => c.dropId === verifiedPeer.dropId);
                if (existing) {
                    if (existing.fingerprint !== verifiedPeer.fingerprint) {
                        log(`[SECURITY] Ignored conflicting contact request claiming Drop-ID of ${existing.alias}.`, 'warn');
                    } else {
                        void sendContactPolicy(existing, 'accepted');
                        log(`[PAIR] ${existing.alias} is already in your contacts.`, 'info');
                    }
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                const ctFallbackId = 'ct:' + core.bytesToHex(core.sha256Fallback(utf8Encoder.encode(record.ciphertext))).slice(0, 32);
                const reqReplay = state.contactRequestReplay.record(
                    `req:${verifiedPeer.dropId}`,
                    verifiedPeer.dropId,
                    payload.msgId || payload.nonce || ctFallbackId,
                    payload.seq
                );
                if (!reqReplay.accepted) {
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                if (payload.nonce) {
                    state.seenNonces.add(payload.nonce);
                    if (state.seenNonces.size > 5000) {
                        state.seenNonces.delete(state.seenNonces.values().next().value);
                    }
                }
                const reqEntry = {
                    dropId: verifiedPeer.dropId,
                    alias: payload.alias || `Peer ${verifiedPeer.fingerprint.slice(0, 6)}`,
                    fingerprint: verifiedPeer.fingerprint,
                    publicKeyArmored: verifiedPeer.publicKeyArmored,
                    avatarBase64: payload.avatarBase64 || null,
                    avatarHash: payload.avatarHash || null,
                    receivedAt: Date.now()
                };
                const prevReqIdx = state.contactRequests.findIndex((r) => r.dropId === reqEntry.dropId);
                if (prevReqIdx >= 0) state.contactRequests[prevReqIdx] = reqEntry;
                else state.contactRequests.push(reqEntry);
                void sendContactPolicy(reqEntry, state.allowUnverifiedMessages ? 'allow' : 'deny');
                renderContactRequests();
                notifyIncoming(payload);
                log(`[PAIR] New verified contact request from ${reqEntry.alias} (${reqEntry.fingerprint.slice(0, 8)}...).`, 'success');
                ackMessages([record.id], mailboxDropId, sourceOrigin);
                return;
            }

            if (payload) {
                const now = Date.now();
                if (typeof payload.ts !== 'number' || !Number.isFinite(payload.ts) ||
                    payload.ts < now - (86400 + 900) * 1000 || payload.ts > now + 900_000) {
                    state.seen.set(record.id, 'done');
                    log('[REPLAY WARNING] Rejected message outside timestamp window.', 'warn');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                if (payload.nonce && state.seenNonces.has(payload.nonce)) {
                    state.seen.set(record.id, 'done');
                    log(`[REPLAY WARNING] Duplicate nonce ${payload.nonce.slice(0, 8)}... ignored.`, 'warn');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
            }

            if (signatureStatus === 'INVALID_SIGNATURE') {
                if (payload?.type === 'introduction' && payload.introDropId) {
                    try {
                        const parsedIntro = await core.parsePeerInput(payload.introArmoredKey, payload.introAlias);
                        const existingIntro = state.contacts.find((c) => c.dropId === parsedIntro.dropId);
                        if (existingIntro && existingIntro.fingerprint !== parsedIntro.fingerprint) {
                            flagContactKeyChanged(existingIntro.dropId, 'invalid signature on key introduction');
                        }
                    } catch (_) {}
                } else if (payload?.replyTo) {
                    for (const c of state.contacts) {
                        const list = state.messagesByChat.get(c.dropId);
                        if (list && list.some((m) => m.payload?.msgId && m.payload.msgId === payload.replyTo)) {
                            flagContactKeyChanged(c.dropId, 'reply signature verification failed against pinned contact key');
                            break;
                        }
                    }
                }
            }

            const matchedContact = signatureStatus === 'VERIFIED' && signerFingerprint
                ? state.contacts.find((c) => c.fingerprint === signerFingerprint)
                : null;
            const resolvedGroup = (signatureStatus === 'VERIFIED' && signerFingerprint && payload?.groupId)
                ? state.groups.find((g) =>
                    g.id === payload.groupId && (g.members || []).some((m) => m.fingerprint === signerFingerprint))
                : null;
            if (payload?.groupId && payload.type !== 'group_invite' && !resolvedGroup) {
                state.seen.set(record.id, 'done');
                ackMessages([record.id], mailboxDropId, sourceOrigin);
                log('[SECURITY] Rejected unsigned or non-member group message.', 'warn');
                return;
            }
            if (payload?.to) {
                const recipientValid = payload.to === identity.dropId ||
                    (resolvedGroup != null && payload.to === resolvedGroup.groupDropId);
                if (!recipientValid) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    log('[SECURITY] Rejected envelope addressed to a different recipient.', 'warn');
                    return;
                }
            }
            const matchedRequest = signatureStatus === 'VERIFIED' && signerFingerprint
                ? state.contactRequests.find((request) => request.fingerprint === signerFingerprint)
                : null;
            const isRequestMessage = payload?.type === 'text' || payload?.type === 'media';
            const isUnverifiedRequest = !resolvedGroup && !matchedContact && matchedRequest != null;
            if (!resolvedGroup && !matchedContact &&
                (!state.allowUnverifiedMessages || !isUnverifiedRequest || !isRequestMessage)
            ) {
                state.seen.set(record.id, 'done');
                ackMessages([record.id], mailboxDropId, sourceOrigin);
                log('[SECURITY] Ignored message without an accepted contact or pending request.', 'warn');
                return;
            }

            if (payload?.nonce) {
                if (state.seenNonces.has(payload.nonce)) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                state.seenNonces.add(payload.nonce);
                if (state.seenNonces.size > 5000) {
                    state.seenNonces.delete(state.seenNonces.values().next().value);
                }
            }

            const targetChatId = resolvedGroup ? resolvedGroup.id : (matchedContact?.dropId || matchedRequest?.dropId);
            const replayScope = resolvedGroup
                ? `group:${resolvedGroup.id}`
                : `direct:${targetChatId || mailboxDropId}`;
            const replaySender = matchedContact?.dropId || matchedRequest?.dropId || payload?.senderAlias || replayScope;
            const ctFallbackMsgId = 'ct:' + core.bytesToHex(core.sha256Fallback(utf8Encoder.encode(record.ciphertext))).slice(0, 32);
            const replayResult = state.antiReplay.record(
                replayScope,
                replaySender,
                payload?.msgId || payload?.nonce || ctFallbackMsgId,
                payload?.seq
            );
            if (!replayResult.accepted) {
                state.seen.set(record.id, 'done');
                log(`[REPLAY WARNING] Duplicate message ${String(payload?.msgId || record.id).slice(0, 10)}... ignored.`, 'warn');
                ackMessages([record.id], mailboxDropId, sourceOrigin);
                return;
            }
            if (replayResult.gapCount > 0 || replayResult.isOutOfOrder) {
                log(`[RELAY ANOMALY] Sequence gap/reorder detected (${replayResult.gapCount} skipped before seq #${payload?.seq}). Unseen message accepted.`, 'warn');
            }

            if (payload?.type === 'receipt') {
                if (!resolvedGroup && signatureStatus === 'VERIFIED' && matchedContact &&
                    !matchedContact.keyChangedWarning && payload.receiptStatus === 'delivered' && payload.receiptMsgId) {
                    const chatMessages = activeMessagesList(matchedContact.dropId);
                    const targetOut = chatMessages.find((m) =>
                        m.isOutgoing && (m.payload?.msgId === payload.receiptMsgId || m.id === payload.receiptMsgId)
                    );
                    if (targetOut && targetOut.deliveryState !== 'DELIVERED_E2EE') {
                        targetOut.deliveryState = 'DELIVERED_E2EE';
                        if (matchedContact.dropId === activeChatId()) renderMessages(false);
                    }
                    log(`[RECEIPT] Signed E2EE delivery receipt verified from ${matchedContact.alias}.`, 'success');
                }
                state.seen.set(record.id, 'done');
                ackMessages([record.id], mailboxDropId, sourceOrigin);
                return;
            }

            if (!resolvedGroup && matchedContact && payload?.type === 'profile_update' && payload.contactPolicy) {
                if (payload.policyForDropId === identity.dropId && matchedContact.outgoingRequestPending) {
                    if (payload.contactPolicy === 'accepted') {
                        matchedContact.outgoingRequestPending = false;
                        matchedContact.remoteAllowsUnverifiedMessages = false;
                    } else if (payload.contactPolicy === 'allow') {
                        matchedContact.remoteAllowsUnverifiedMessages = true;
                    } else if (payload.contactPolicy === 'deny') {
                        matchedContact.remoteAllowsUnverifiedMessages = false;
                    }
                    renderPeerAndHeader();
                }
                if (!payload.profileAlias && !payload.avatarBase64 && !payload.avatarHash) {
                    state.seen.set(record.id, 'done');
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
            }

            if (payload && signatureStatus === 'VERIFIED' && matchedContact) {
                if (payload.type === 'clear_chat' && !resolvedGroup) {
                    state.messagesByChat.set(matchedContact.dropId, []);
                    state.unreadByChat.set(matchedContact.dropId, 0);
                    state.seen.set(record.id, 'done');
                    log(`[CHAT] ${matchedContact.alias} cleared this chat for both sides.`, 'warn');
                    renderChatList();
                    if (matchedContact.dropId === activeChatId()) renderMessages(true);
                    ackMessages([record.id], mailboxDropId, sourceOrigin);
                    return;
                }
                if (payload.type === 'profile_update') {
                    if (payload.profileAlias) matchedContact.alias = payload.profileAlias;
                    if (payload.avatarClear === true) {
                        matchedContact.avatarBase64 = null;
                        matchedContact.avatarHash = null;
                    } else if (payload.avatarBase64 && isValidBase64(payload.avatarBase64)) {
                        matchedContact.avatarBase64 = payload.avatarBase64;
                        matchedContact.avatarHash = payload.avatarHash;
                    }
                    renderPeerAndHeader();
                } else if (payload.type === 'group_control' && payload.action === 'key_rotate' && payload.newSharedKey) {
                    const targetGroup = state.groups.find((g) => g.id === payload.groupId);
                    if (targetGroup && targetGroup.members.some((m) => m.dropId === matchedContact.dropId)) {
                        targetGroup.sharedKeyBase64 = payload.newSharedKey;
                        log(`[GROUP] ${matchedContact.alias} rotated AES-256 key for ${targetGroup.name}.`, 'warn');
                    }
                }
            }

            let fallbackText = '';
            let unsupportedWire = false;
            if (!payload) {
                const rawStr = new TextDecoder().decode(plainBytes);
                try {
                    const obj = JSON.parse(rawStr.trim());
                    if (obj && typeof obj === 'object' && ('v' in obj || 'type' in obj)) {
                        unsupportedWire = true;
                    } else {
                        fallbackText = rawStr;
                    }
                } catch (_) {
                    fallbackText = rawStr;
                }
            }

            const verifiedGroupMember = resolvedGroup && signerFingerprint
                ? (resolvedGroup.members || []).find((m) => m.fingerprint === signerFingerprint)
                : null;
            const safePayload = (resolvedGroup && payload)
                ? { ...payload, senderAlias: verifiedGroupMember?.alias || matchedContact?.alias || payload.senderAlias }
                : payload;

            upsertMessage(targetChatId, {
                id: record.id,
                isOutgoing: false,
                isGroup: Boolean(resolvedGroup),
                timestamp: record.createdAt || Date.now(),
                payload: safePayload,
                fallbackText,
                unsupportedWire,
                signatureStatus,
                signerFingerprint,
                isUnverifiedRequest,
                ciphertext: record.ciphertext,
                showArmor: false,
                failed: false
            });

            if (targetChatId !== activeChatId() && !isAuxiliaryPayload(payload)) {
                state.unreadByChat.set(targetChatId, (state.unreadByChat.get(targetChatId) || 0) + 1);
            }
            state.seen.set(record.id, 'done');
            log(`[RECV] ${resolvedGroup ? 'Group message decrypted' : `Message decrypted (${signatureStatus})`}.`,
                resolvedGroup || signatureStatus === 'VERIFIED' ? 'success' : 'warn');
            renderChatList();
            renderMessageRequestInbox();
            if (targetChatId === activeChatId()) renderMessages(false);
            notifyIncoming(payload);
            ackMessages([record.id], mailboxDropId, sourceOrigin);

            // Send automatic signed E2EE delivery receipt ONLY for accepted, verified direct contacts (never requests, groups, self, or receipts).
            const isSelfChat = Boolean(matchedContact && matchedContact.dropId === identity.dropId);
            const receiptWorthy = payload &&
                ['text', 'media', 'poll', 'group_invite', 'introduction'].includes(payload.type) &&
                Boolean(payload.msgId);
            if (state.e2eeReceiptsEnabled && !resolvedGroup && matchedContact &&
                !isSelfChat && !matchedContact.outgoingRequestPending &&
                !matchedContact.keyChangedWarning && !isUnverifiedRequest &&
                signatureStatus === 'VERIFIED' && receiptWorthy) {
                const receiptBytes = core.buildDeliveryReceipt(payload.msgId, 'delivered', {
                    to: matchedContact.dropId,
                    seq: nextOutgoingSeq(matchedContact.dropId)
                });
                queueSend(() => encryptAndPostDirect(matchedContact, receiptBytes)).catch(() => {});
            }
        } catch (e) {
            if (state.identity !== identity) return;
            state.seen.set(record.id, 'failed');
            log(`[RECV] Could not decrypt message: ${e.message}`, 'error');
            const fallbackChatId = activeChatId();
            upsertMessage(fallbackChatId, {
                id: record.id,
                isOutgoing: false,
                isGroup: false,
                timestamp: record.createdAt || Date.now(),
                payload: null,
                failed: true,
                ciphertext: record.ciphertext,
                showArmor: false
            });
            if (fallbackChatId === activeChatId()) renderMessages(false);
        }
    }

    // ------------------------------------------------------------------ connection

    function closeSocketOnly() {
        state.gen++;
        state.confirmed = false;
        const ws = state.ws;
        state.ws = null;
        if (ws) { try { ws.close(1000); } catch (_) {} }
    }

    function scheduleReconnect() {
        if (state.disposed || state.authFailed || !state.identity) return;
        if (state.reconnectTimer) win.clearTimeout(state.reconnectTimer);
        const wait = backoffMs(state.attempt);
        state.attempt++;
        state.reconnectTimer = win.setTimeout(() => { state.reconnectTimer = null; connect(); }, wait);
    }

    function handleAuthFailed() {
        state.authFailed = true;
        if (state.reconnectTimer) { win.clearTimeout(state.reconnectTimer); state.reconnectTimer = null; }
        closeSocketOnly();
        setStatus('AUTH_FAILED');
        log('[RELAY] Mailbox access token rejected.', 'error');
    }

    async function pollPending(gen, dropId = state.identity?.dropId, readToken = state.identity?.readToken, targetOrigin = null) {
        if (!dropId || !readToken) return;
        const capturedIdentity = state.identity;
        try {
            const r = await api('GET', `/api/v2/inbox/${dropId}`, {
                token: readToken,
                baseUrl: targetOrigin || undefined
            });
            if (state.identity !== capturedIdentity) return;
            if (r.status === 401 && dropId === capturedIdentity?.dropId) { handleAuthFailed(); return; }
            if (r.ok && r.json && Array.isArray(r.json.messages)) {
                const msgSource = r.baseUrl || normalizeRelayUrl(targetOrigin) || resolvedRelayBase();
                for (const m of r.json.messages) await enqueueIncoming(m, dropId, msgSource);
            }
        } catch (e) {
            if (gen === state.gen) log(`[RELAY] Inbox check failed: ${e.message}`, 'warn');
        }
    }

    function subscribeDropOnSocket(ws, dropId, readToken) {
        if (!ws || ws.readyState !== 1) return;
        ws.send(JSON.stringify({ type: 'SUBSCRIBE', dropId, readToken }));
    }

    function connect() {
        closeSocketOnly();
        const id = state.identity;
        if (!id || state.disposed) return;
        if (!hasRelayConfigured()) { setStatus('OFFLINE'); return; }

        const wsOrigin = resolvedRelayBase();
        if (!wsOrigin) { setStatus('OFFLINE'); return; }
        state.activeRelayUrl = wsOrigin;
        renderRelayTrustModal();

        setStatus('CONNECTING');
        const gen = ++state.gen;
        let ws;
        try {
            ws = new WS(wsOrigin.replace(/^http/, 'ws') + '/api/v2/live');
        } catch (_) {
            const alt = wsOrigin === primaryOrigin() ? backupOrigin() : primaryOrigin();
            if (alt && alt !== wsOrigin) state.activeRelayUrl = alt;
            setStatus('OFFLINE');
            scheduleReconnect();
            return;
        }
        state.ws = ws;

        ws.onopen = () => {
            if (gen !== state.gen) return;
            state.attempt = 0;
            subscribeDropOnSocket(ws, id.dropId, id.readToken);
            pollPending(gen, id.dropId, id.readToken, wsOrigin);
            const backupBase = backupOrigin();
            if (backupBase && backupBase !== wsOrigin) {
                pollPending(gen, id.dropId, id.readToken, backupBase);
            }
            for (const g of state.groups) {
                subscribeDropOnSocket(ws, g.groupDropId, g.groupReadToken);
                pollPending(gen, g.groupDropId, g.groupReadToken, wsOrigin);
                if (backupBase && backupBase !== wsOrigin) {
                    pollPending(gen, g.groupDropId, g.groupReadToken, backupBase);
                }
            }
        };

        ws.onmessage = (evt) => {
            if (gen !== state.gen || typeof evt.data !== 'string') return;
            let data;
            try { data = JSON.parse(evt.data); } catch (_) { return; }
            if (data.type === 'SUBSCRIBED') {
                if (data.dropId === id.dropId) {
                    state.confirmed = true;
                    setStatus('CONNECTED');
                    log('[RELAY] Subscribed to your drop.', 'success');
                    void refreshRelayInfo(wsOrigin);
                }
                for (const [mid, st] of state.seen) if (st === 'failed') state.seen.delete(mid);
            } else if (data.type === 'AUTH_FAILED') {
                if (!data.dropId || data.dropId === id.dropId) handleAuthFailed();
            } else if (data.type === 'MESSAGE' && data.message) {
                enqueueIncoming(data.message, data.dropId || id.dropId, wsOrigin);
            }
        };

        const lost = () => {
            if (gen !== state.gen) return;
            state.gen++;
            state.confirmed = false;
            const p = primaryOrigin();
            const b = backupOrigin();
            if (p && b && p !== b) {
                state.activeRelayUrl = wsOrigin === p ? b : p;
                renderRelayTrustModal();
                log(`[RELAY] Relay offline; failing over to ${state.activeRelayUrl}.`, 'warn');
            }
            setStatus('OFFLINE');
            scheduleReconnect();
        };
        ws.onclose = lost;
        ws.onerror = lost;
    }

    // ------------------------------------------------------------------ sending

    function friendlySendError(status, json) {
        if (status === 429) return 'rate limit reached or mailbox is full';
        if (status === 503) return 'the relay is at capacity';
        if (status === 413) return 'the message is too large for the relay';
        return (json && json.error) || `relay returned HTTP ${status}`;
    }

    async function postCiphertextWithRouting(dropId, ciphertext, relayTtl) {
        const p = primaryOrigin();
        const b = backupOrigin();
        if (state.splitRoutingEnabled && p && b && p !== b) {
            const results = await Promise.allSettled([
                api('POST', '/api/v2/send', { body: { dropId, ciphertext, ttlSeconds: relayTtl }, baseUrl: p }),
                api('POST', '/api/v2/send', { body: { dropId, ciphertext, ttlSeconds: relayTtl }, baseUrl: b })
            ]);
            const fulfilled = results
                .filter((x) => x.status === 'fulfilled')
                .map((x) => x.value);
            const firstOk = fulfilled.find((r) => r.ok);
            if (firstOk) return firstOk;
            const firstFail = fulfilled[0];
            if (firstFail) throw new Error(friendlySendError(firstFail.status, firstFail.json));
            const err = results.find((x) => x.status === 'rejected')?.reason;
            throw err || new Error('Split-routing send failed on both relays');
        }
        const r = await api('POST', '/api/v2/send', {
            body: { dropId, ciphertext, ttlSeconds: relayTtl }
        });
        if (!r.ok) throw new Error(friendlySendError(r.status, r.json));
        return r;
    }

    async function encryptAndPostDirect(contact, payloadBytes, relayTtl = DEFAULT_TTL_SECONDS) {
        const ciphertext = await core.encryptSigned(payloadBytes, contact.publicKeyArmored, state.identity.privateKeyArmored);
        const r = await postCiphertextWithRouting(contact.dropId, ciphertext, relayTtl);
        return { ciphertext, messageId: r.json?.messageId };
    }

    async function encryptAndPostGroup(group, payloadBytes, relayTtl = DEFAULT_TTL_SECONDS) {
        const members = Array.isArray(group.members) ? group.members.filter((m) => m && m.dropId && m.publicKeyArmored) : [];
        if (members.length === 0) {
            throw new Error('Cannot send group message without verified member keys');
        }
        let lastResult = null;
        for (const member of members) {
            lastResult = await encryptAndPostDirect(member, payloadBytes, relayTtl);
        }
        return lastResult || { ciphertext: '', messageId: null };
    }

    async function sendToActiveChat(payloadBytes, destination = null) {
        const activeGroup = destination ? destination.group : getActiveGroup();
        const activeContact = destination ? destination.contact : getActiveContact();
        const isPendingRequest = state.activeChat?.type === 'request' &&
            state.contactRequests.some((request) => request.dropId === state.activeChat.id);
        if (isPendingRequest && !state.allowUnverifiedMessages) {
            throw new Error(getStrings(state.lang).requestReplyDisabled);
        }
        if (activeContact?.outgoingRequestPending) {
            const payload = core.parseWire(payloadBytes);
            if (!activeContact.remoteAllowsUnverifiedMessages) {
                throw new Error(getStrings(state.lang).requestReplyDisabled);
            }
            if (!['text', 'media'].includes(payload?.type)) {
                throw new Error(getStrings(state.lang).requestContentRestricted);
            }
        }
        const ttl = state.ttlSeconds > 0 ? state.ttlSeconds : DEFAULT_TTL_SECONDS;
        const sent = activeGroup
            ? await encryptAndPostGroup(activeGroup, payloadBytes, ttl)
            : await encryptAndPostDirect(activeContact, payloadBytes, ttl);

        const chatId = destination?.chatId || (activeGroup ? activeGroup.id : activeContact.dropId);
        upsertMessage(chatId, {
            id: sent.messageId || `local-${Date.now()}-${Math.random()}`,
            isOutgoing: true,
            isGroup: Boolean(activeGroup),
            timestamp: Date.now(),
            payload: core.parseWire(payloadBytes),
            ciphertext: sent.ciphertext,
            deliveryState: 'SENT_TO_RELAY',
            showArmor: false
        });
        renderChatList();
        if (chatId === activeChatId()) renderMessages(true);
    }

    function queueSend(task) {
        state.sendChain = state.sendChain.then(task).catch((e) => {
            log(`Send failed: ${e.message}`, 'error');
        });
        return state.sendChain;
    }

    async function handleSend(event) {
        event.preventDefault();
        const input = $('message-input');
        const text = input.value.trim();
        const attachment = state.attachment;
        if (!text && !attachment) return;

        if (!state.identity) { log('No keys in this tab. Click New Identity first.', 'error'); return; }
        if (state.activeChat?.type === 'request' && !state.allowUnverifiedMessages) {
            log(getStrings(state.lang).requestReplyDisabled, 'warn');
            return;
        }
        const activeContact = getActiveContact();
        if (activeContact?.outgoingRequestPending && !activeContact.remoteAllowsUnverifiedMessages) {
            log(getStrings(state.lang).requestReplyDisabled, 'warn');
            return;
        }
        const activeGroup = getActiveGroup();
        if (!activeGroup && (!activeContact || !activeContact.dropId)) {
            showPeerError('Save your peer\'s public key first. It must include a Drop-ID.');
            return;
        }
        showPeerError('');
        input.value = '';
        const protectedOnly = Boolean($('attachment-protected-toggle')?.checked);
        const replyTo = state.replyToMsg ? (state.replyToMsg.payload?.msgId || state.replyToMsg.id) : null;
        state.replyToMsg = null;
        renderReplyBar();
        clearAttachment();

        const outScope = activeGroup ? `group:${activeGroup.id}` : activeContact.dropId;
        const commonOpts = {
            senderAlias: state.userAlias || undefined,
            groupId: activeGroup ? activeGroup.id : undefined,
            to: activeGroup ? activeGroup.groupDropId : activeContact.dropId,
            ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
            replyTo: replyTo || undefined
        };

        if (attachment) {
            const mediaOpts = { ...commonOpts, allowSave: !protectedOnly, seq: nextOutgoingSeq(outScope) };
            await queueSend(() => {
                log(`[SEND] Encrypting ${attachment.filename}...`, 'info');
                return sendToActiveChat(core.buildMedia(attachment.mimeType, attachment.filename, attachment.bytes, mediaOpts));
            });
        }
        if (text) {
            const textOpts = { ...commonOpts, seq: nextOutgoingSeq(outScope) };
            await queueSend(() => sendToActiveChat(core.buildText(text, textOpts)));
        }
    }

    function renderPollOptions(values, focusIndex = -1) {
        const container = $('poll-options');
        if (!container) return;
        const s = getStrings(state.lang);
        container.textContent = '';
        values.forEach((value, index) => {
            const row = doc.createElement('div');
            row.className = 'poll-option-row';
            const input = doc.createElement('input');
            input.type = 'text';
            input.className = 'text-input poll-option-input';
            input.maxLength = 100;
            input.required = true;
            input.autocomplete = 'off';
            input.value = value;
            input.placeholder = `${s.pollOptionPlaceholder} ${index + 1}`;
            row.appendChild(input);

            const remove = doc.createElement('button');
            remove.type = 'button';
            remove.className = 'link-btn poll-option-remove';
            remove.textContent = '×';
            remove.disabled = values.length <= 2;
            remove.setAttribute('aria-label', s.pollOptionRemove);
            remove.title = s.pollOptionRemove;
            remove.addEventListener('click', () => {
                renderPollOptions(values.filter((_, optionIndex) => optionIndex !== index));
            });
            row.appendChild(remove);
            container.appendChild(row);
            if (index === focusIndex) input.focus();
        });
        if ($('poll-add-option')) $('poll-add-option').disabled = values.length >= 10;
    }

    function openPollModal() {
        if (state.activeChat?.type === 'request') {
            log(getStrings(state.lang).requestContentRestricted, 'warn');
            return;
        }
        const modal = $('poll-modal');
        if (!modal) return;
        $('poll-question').value = '';
        $('poll-error').textContent = '';
        $('poll-error').classList.add('hidden');
        renderPollOptions(['', '']);
        modal.classList.remove('hidden');
        $('poll-question').focus();
    }

    function closePollModal() {
        $('poll-modal')?.classList.add('hidden');
    }

    function handlePollSubmit(event) {
        event.preventDefault();
        const s = getStrings(state.lang);
        const question = $('poll-question').value.trim();
        const options = Array.from(doc.querySelectorAll('.poll-option-input'))
            .map((input) => input.value.trim());
        const normalizedOptions = options.map((option) => option.toLowerCase());
        const error = $('poll-error');
        const activeGroup = getActiveGroup();
        const activeContact = getActiveContact();

        const showError = (message) => {
            error.textContent = message;
            error.classList.remove('hidden');
        };
        if (state.activeChat?.type === 'request') return showError(s.requestContentRestricted);
        if (!state.identity) return showError(s.pollNeedIdentity);
        if (!activeGroup && (!activeContact || !activeContact.dropId)) return showError(s.pollNeedChat);
        if (!question || question.length > 300 || options.length < 2 || options.length > 10 ||
            options.some((option) => !option || option.length > 100) ||
            new Set(normalizedOptions).size !== normalizedOptions.length) {
            return showError(s.pollInvalid);
        }

        const destination = {
            group: activeGroup,
            contact: activeContact,
            chatId: activeGroup ? activeGroup.id : activeContact.dropId
        };
        const pollScope = activeGroup ? `group:${activeGroup.id}` : activeContact.dropId;
        const payloadBytes = core.buildPoll(
            question,
            options.map((text) => ({ id: core.randomHex16(), text })),
            {
                senderAlias: state.userAlias || undefined,
                groupId: activeGroup ? activeGroup.id : undefined,
                to: activeGroup ? activeGroup.groupDropId : activeContact.dropId,
                ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
                seq: nextOutgoingSeq(pollScope)
            }
        );
        closePollModal();
        void queueSend(async () => {
            log('[SEND] Creating poll...', 'info');
            await sendToActiveChat(payloadBytes, destination);
        });
    }

    function sendPollVote(pollId, optionId) {
        if (state.activeChat?.type === 'request') {
            log(getStrings(state.lang).requestContentRestricted, 'warn');
            return;
        }
        const chatId = activeChatId();
        const messages = activeMessagesList(chatId);
        const poll = messages.find((message) =>
            message.payload?.type === 'poll' && message.payload.msgId === pollId
        );
        const pendingKey = `${chatId}:${pollId}`;
        if (!poll || !poll.payload.options.some((option) => option.id === optionId) ||
            getPollResults(messages, pollId).hasVoted || state.pendingPollVotes.has(pendingKey)) return;

        if (!state.identity) {
            showPeerError(getStrings(state.lang).pollNeedIdentity);
            return;
        }
        const activeGroup = getActiveGroup();
        const activeContact = getActiveContact();
        if (!activeGroup && (!activeContact || !activeContact.dropId)) {
            showPeerError(getStrings(state.lang).pollNeedChat);
            return;
        }
        const destination = {
            group: activeGroup,
            contact: activeContact,
            chatId
        };
        const voteScope = activeGroup ? `group:${activeGroup.id}` : activeContact.dropId;
        const payloadBytes = core.buildPollVote(pollId, optionId, {
            senderAlias: state.userAlias || undefined,
            groupId: activeGroup ? activeGroup.id : undefined,
            to: activeGroup ? activeGroup.groupDropId : activeContact.dropId,
            ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
            seq: nextOutgoingSeq(voteScope)
        });
        state.pendingPollVotes.add(pendingKey);
        renderMessages(false);
        void queueSend(() => sendToActiveChat(payloadBytes, destination)).finally(() => {
            state.pendingPollVotes.delete(pendingKey);
            if (chatId === activeChatId()) renderMessages(false);
        });
    }

    function sendReaction(targetMsg, emoji) {
        if (!targetMsg) return;
        const chatId = activeChatId();
        if (!chatId || !state.identity) return;
        const activeGroup = getActiveGroup();
        const activeContact = getActiveContact();
        if (!activeGroup && (!activeContact || !activeContact.dropId)) return;

        const targetMsgId = targetMsg.payload?.msgId || targetMsg.id;
        if (!targetMsgId) return;
        const cleanEmoji = String(emoji || '').trim();
        const existing = getMessageReactions(activeMessagesList(), targetMsg);
        const currentMine = existing.find((r) => r.reactedByMe)?.emoji || null;
        const nextEmoji = cleanEmoji && currentMine === cleanEmoji ? '' : cleanEmoji;

        const destination = { group: activeGroup, contact: activeContact, chatId };
        const reactScope = activeGroup ? `group:${activeGroup.id}` : activeContact.dropId;
        const payloadBytes = core.buildReaction(targetMsgId, nextEmoji, {
            senderAlias: state.userAlias || undefined,
            groupId: activeGroup ? activeGroup.id : undefined,
            to: activeGroup ? activeGroup.groupDropId : activeContact.dropId,
            ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
            seq: nextOutgoingSeq(reactScope)
        });
        void queueSend(() => sendToActiveChat(payloadBytes, destination)).then(() => {
            if (chatId === activeChatId()) renderMessages(false);
        });
    }

    // ------------------------------------------------------------------ groups & introductions

    async function joinGroupFromInvite(payload) {
        const myDrop = state.identity?.dropId?.toLowerCase();
        const candidateId = payload.groupId || core.randomHex16();
        if (!candidateId || candidateId.length > 128 || core.isValidHex32(candidateId)) {
            log('[GROUP] Rejected group invite with invalid groupId.', 'warn');
            return;
        }
        if (candidateId.toLowerCase() === myDrop ||
            state.contacts.some((c) => c.dropId.toLowerCase() === candidateId.toLowerCase())) {
            log('[GROUP] Rejected group invite colliding with direct contact ID.', 'warn');
            return;
        }
        if (state.groups.some((g) => g.id === candidateId || g.groupDropId === payload.groupDropId)) return;
        const invitedMembers = Array.isArray(payload.members)
            ? payload.members.slice(0, 64).filter((m) => m && m.dropId && m.dropId.toLowerCase() !== myDrop && m.publicKeyArmored)
            : [];
        const dedupedMembers = [];
        const seenDrops = new Set();
        for (const m of invitedMembers) {
            const normDrop = String(m.dropId).trim().toLowerCase();
            if (seenDrops.has(normDrop)) continue;
            let parsed;
            try {
                parsed = await core.parsePeerKey(m.publicKeyArmored);
            } catch (_) {
                continue;
            }
            if (!parsed || !parsed.dropId || parsed.dropId.toLowerCase() !== normDrop) continue;
            const claimedFp = String(m.fingerprint || '').replace(/\s+/g, '').toUpperCase();
            const parsedFp = String(parsed.fingerprint || '').replace(/\s+/g, '').toUpperCase();
            if (claimedFp && claimedFp !== parsedFp) continue;
            const existingContact = state.contacts.find((c) => c.dropId.toLowerCase() === normDrop);
            if (existingContact && existingContact.fingerprint.replace(/\s+/g, '').toUpperCase() !== parsedFp) {
                log(`[GROUP] Skipped member ${normDrop.slice(0, 8)} due to contact fingerprint mismatch.`, 'warn');
                continue;
            }
            seenDrops.add(normDrop);
            dedupedMembers.push({
                dropId: parsed.dropId,
                alias: m.alias || parsed.alias || 'Member',
                publicKeyArmored: parsed.publicKeyArmored,
                fingerprint: parsed.fingerprint
            });
        }
        const group = {
            id: candidateId,
            name: payload.groupName || 'Encrypted Group',
            groupDropId: payload.groupDropId,
            groupReadToken: payload.groupReadToken,
            sharedKeyBase64: payload.sharedKey,
            members: dedupedMembers,
            createdAt: Date.now(),
            isAdmin: false
        };
        state.groups.push(group);
        log(`[GROUP] Joined "${group.name}".`, 'success');
        selectChat('group', group.id);
    }

    async function acceptContactIntroduction(payload) {
        try {
            const parsed = await core.parsePeerInput(payload.introArmoredKey, payload.introAlias);
            if (!parsed.dropId || parsed.dropId !== payload.introDropId || parsed.dropId === state.identity?.dropId) {
                throw new Error('Introduction Drop-ID does not match the PGP key or points to your own identity');
            }
            const existingByDrop = state.contacts.find((c) => c.dropId === parsed.dropId);
            if (existingByDrop) {
                if (existingByDrop.fingerprint !== parsed.fingerprint) {
                    flagContactKeyChanged(existingByDrop.dropId, 'contact introduction key mismatch');
                    throw new Error('Introduction fingerprint mismatch for existing contact');
                }
                throw new Error('Contact is already in your contact list');
            }
            if (state.contacts.some((c) => c.fingerprint === parsed.fingerprint)) {
                throw new Error('Contact is already in your contact list');
            }
            registerContact(parsed);
            renderPeerAndHeader();
            log(`[INTRO] Added contact "${parsed.alias}".`, 'success');
        } catch (e) {
            log(`[INTRO] Could not add contact: ${e.message}`, 'error');
        }
    }

    function openCreateGroupModal() {
        const list = $('group-members-list');
        const err = $('group-modal-error');
        err?.classList.add('hidden');
        list.textContent = '';
        if (state.contacts.length === 0) {
            err.textContent = getStrings(state.lang).noContactsAvailable;
            err.classList.remove('hidden');
        } else {
            for (const c of state.contacts) {
                const label = doc.createElement('label');
                label.className = 'check-item';
                const cb = doc.createElement('input');
                cb.type = 'checkbox';
                cb.value = c.dropId;
                cb.checked = true;
                label.appendChild(cb);
                const span = doc.createElement('span');
                span.textContent = `${c.alias} (${c.fingerprint.slice(0, 8)}...)`;
                label.appendChild(span);
                list.appendChild(label);
            }
        }
        $('group-name-input').value = '';
        $('group-modal').classList.remove('hidden');
    }

    async function submitCreateGroup() {
        const name = $('group-name-input').value.trim();
        const err = $('group-modal-error');
        if (!name) {
            err.textContent = 'Group name is required.';
            err.classList.remove('hidden');
            return;
        }
        const selectedDrops = Array.from($('group-members-list').querySelectorAll('input[type="checkbox"]:checked')).map((x) => x.value);
        const members = state.contacts.filter((c) => selectedDrops.includes(c.dropId));
        if (members.length === 0) {
            err.textContent = 'Select at least one member.';
            err.classList.remove('hidden');
            return;
        }

        const groupReadToken = core.randomHex32();
        const groupDropId = await core.deriveDropId(groupReadToken);
        const group = {
            id: core.randomHex16(),
            name: core.sanitizeAlias(name) || 'Encrypted Group',
            groupDropId,
            groupReadToken,
            sharedKeyBase64: core.generateGroupKey(),
            members: members.map((m) => ({
                dropId: m.dropId,
                alias: m.alias,
                publicKeyArmored: m.publicKeyArmored,
                fingerprint: m.fingerprint
            })),
            createdAt: Date.now(),
            isAdmin: true
        };
        state.groups.push(group);
        const selfMember = state.identity ? [{
            dropId: state.identity.dropId,
            alias: state.userAlias || `Peer ${(state.identity.fingerprint || '').slice(0, 6)}`,
            publicKeyArmored: state.identity.publicKeyArmored,
            fingerprint: state.identity.fingerprint
        }] : [];
        const fullRoster = [...selfMember, ...group.members];
        for (const m of members) {
            const inviteBytes = core.buildGroupInvite({
                groupId: group.id,
                groupName: group.name,
                groupDropId: group.groupDropId,
                groupReadToken: group.groupReadToken,
                sharedKey: group.sharedKeyBase64,
                members: fullRoster.filter((entry) => entry.dropId !== m.dropId),
                senderAlias: state.userAlias,
                to: m.dropId,
                seq: nextOutgoingSeq(m.dropId)
            });
            queueSend(() => encryptAndPostDirect(m, inviteBytes));
        }
        $('group-modal').classList.add('hidden');
        log(`[GROUP] Created "${group.name}" & sent ${members.length} E2EE invite(s).`, 'success');
        selectChat('group', group.id);
    }

    function openGroupManageModal() {
        const g = getActiveGroup();
        if (!g) return;
        $('group-manage-info').textContent = `Group: ${g.name}\nDrop-ID: ${g.groupDropId}\nMembers: ${g.members.length}`;
        $('group-manage-modal').classList.remove('hidden');
    }

    async function rotateGroupKey() {
        const g = getActiveGroup();
        if (!g) return;
        const newKey = core.generateGroupKey();
        g.sharedKeyBase64 = newKey;
        for (const m of g.members) {
            const c = state.contacts.find((x) => x.dropId === m.dropId);
            if (c) {
                const ctrlBytes = core.buildGroupControl({
                    groupId: g.id,
                    action: 'key_rotate',
                    newSharedKey: newKey,
                    senderAlias: state.userAlias,
                    to: c.dropId,
                    seq: nextOutgoingSeq(c.dropId)
                });
                queueSend(() => encryptAndPostDirect(c, ctrlBytes));
            }
        }
        $('group-manage-modal').classList.add('hidden');
        log(`[GROUP] Rotated AES-256 key for "${g.name}".`, 'success');
    }

    async function leaveActiveGroup() {
        const g = getActiveGroup();
        if (!g) return;
        const ctrlBytes = core.buildGroupControl({
            groupId: g.id,
            action: 'leave',
            targetDropId: state.identity?.dropId,
            senderAlias: state.userAlias,
            to: g.groupDropId,
            seq: nextOutgoingSeq(`group:${g.id}`)
        });
        queueSend(() => encryptAndPostGroup(g, ctrlBytes));
        state.groups = state.groups.filter((x) => x.id !== g.id);
        state.activeChat = state.contacts[0] ? { type: 'direct', id: state.contacts[0].dropId } : null;
        $('group-manage-modal').classList.add('hidden');
        renderPeerAndHeader();
        renderMessages(true);
    }

    function openIntroduceModal() {
        const active = getActiveContact();
        if (!active || state.contacts.length < 2) return;
        const sel = $('introduce-select');
        sel.textContent = '';
        for (const c of state.contacts) {
            if (c.dropId === active.dropId) continue;
            const opt = doc.createElement('option');
            opt.value = c.dropId;
            opt.textContent = `${c.alias} (${c.fingerprint.slice(0, 8)}...)`;
            sel.appendChild(opt);
        }
        $('introduce-modal').classList.remove('hidden');
    }

    async function submitIntroduce() {
        const active = getActiveContact();
        const target = state.contacts.find((c) => c.dropId === $('introduce-select').value);
        if (!active || !target) return;
        const sc = await core.safetyCode(state.identity.fingerprint, target.fingerprint);
        const bytes = core.buildIntroduction({
            introAlias: target.alias,
            introDropId: target.dropId,
            introArmoredKey: target.publicKeyArmored,
            introSafetyCode: sc,
            senderAlias: state.userAlias,
            to: active.dropId,
            seq: nextOutgoingSeq(active.dropId)
        });
        await queueSend(() => sendToActiveChat(bytes));
        $('introduce-modal').classList.add('hidden');
        log(`[INTRO] Sent introduction of ${target.alias} to ${active.alias}.`, 'success');
    }

    // ------------------------------------------------------------------ avatar & profile broadcast

    async function handleAvatarPicked(event) {
        const file = event.target.files?.[0];
        if (!file) return;
        if (!isInlineImageType(file.type)) {
            log('Avatar must be PNG, JPEG, or WebP.', 'error');
            return;
        }
        if (file.size > MAX_AVATAR_BYTES) {
            log('Avatar must be 25 KB or smaller.', 'error');
            return;
        }
        const bytes = new Uint8Array(await file.arrayBuffer());
        const b64 = core.bytesToBase64(bytes);
        const hash = core.bytesToHex(await core.sha256(bytes));
        state.myAvatarBase64 = b64;
        state.myAvatarHash = hash;
        renderIdentity();
        log('[PROFILE] Avatar updated in RAM. Click Sync Profile to broadcast.', 'info');
    }

    async function broadcastProfile() {
        if (!state.identity) return;
        state.userAlias = core.sanitizeAlias($('my-alias-input')?.value || '');
        if (state.contacts.length === 0) {
            log('[PROFILE] Alias saved locally (no contacts to sync yet).', 'info');
            return;
        }
        for (const c of state.contacts) {
            const allowAvatar = state.avatarPrivacyMode === 'all_verified' && Boolean(c.verified);
            const clearAvatar = state.avatarPrivacyMode === 'nobody' || !Boolean(c.verified);
            const bytes = core.buildProfileUpdate({
                profileAlias: state.userAlias || undefined,
                avatarBase64: allowAvatar ? (state.myAvatarBase64 || undefined) : undefined,
                avatarHash: allowAvatar ? (state.myAvatarHash || undefined) : undefined,
                avatarClear: clearAvatar ? true : undefined,
                senderAlias: state.userAlias || undefined,
                to: c.dropId,
                seq: nextOutgoingSeq(c.dropId)
            });
            queueSend(() => encryptAndPostDirect(c, bytes));
        }
        log(`[PROFILE] Broadcast profile update to ${state.contacts.length} contact(s).`, 'success');
    }

    // ------------------------------------------------------------------ .gkbackup export / import

    function openBackupModal(mode) {
        state.backupMode = mode;
        const s = getStrings(state.lang);
        $('backup-modal-title').textContent = mode === 'export' ? s.backupModalExportTitle : s.backupModalImportTitle;
        $('backup-file-row').classList.toggle('hidden', mode !== 'import');
        $('backup-passphrase').value = '';
        $('backup-error').classList.add('hidden');
        if ($('backup-file-input')) $('backup-file-input').value = '';
        $('backup-modal').classList.remove('hidden');
    }

    async function submitBackup() {
        const pass = $('backup-passphrase').value;
        const err = $('backup-error');
        err.classList.add('hidden');
        try {
            if (state.backupMode === 'export') {
                const content = await core.exportEncryptedBackup({
                    identity: state.identity,
                    userAlias: state.userAlias,
                    relayUrl: resolvedRelayBase() || origin,
                    myAvatarBase64: state.myAvatarBase64,
                    myAvatarHash: state.myAvatarHash,
                    contacts: state.contacts,
                    groups: state.groups
                }, pass);
                const blob = new (env.Blob || win.Blob)([content], { type: 'application/json' });
                const url = env.URL.createObjectURL(blob);
                const a = doc.createElement('a');
                a.href = url;
                a.download = `ghostkey-backup-${new Date().toISOString().slice(0, 10)}.gkbackup`;
                doc.body.appendChild(a);
                a.click();
                doc.body.removeChild(a);
                env.URL.revokeObjectURL(url);
                $('backup-modal').classList.add('hidden');
                log('[BACKUP] Exported encrypted .gkbackup.', 'success');
            } else {
                const file = $('backup-file-input').files?.[0];
                if (!file) throw new Error('Select a .gkbackup file first');
                const jsonStr = await file.text();
                const restored = await core.importEncryptedBackup(jsonStr, pass);
                const derivedDrop = await core.deriveDropId(restored.identity.readToken);
                if (!restored.identity?.dropId || derivedDrop !== restored.identity.dropId.toLowerCase()) {
                    throw new Error('Backup identity Drop-ID does not match Read-Token');
                }
                state.identity = restored.identity;
                state.userAlias = restored.userAlias || '';
                state.myAvatarBase64 = restored.myAvatarBase64 || null;
                state.myAvatarHash = restored.myAvatarHash || null;
                state.contacts = restored.contacts || [];
                state.groups = restored.groups || [];
                const parsedBackupRelay = restored.relayUrl ? ui.parseRelayImportInput(restored.relayUrl) : null;
                const backupRelay = parsedBackupRelay?.primaryUrl ? normalizeRelayUrl(parsedBackupRelay.primaryUrl) : '';
                if (!state.relayApiUrl && backupRelay) {
                    state.relayApiUrl = backupRelay;
                    state.activeRelayUrl = backupRelay;
                }
                state.seen.clear();
                state.seenNonces.clear();
                state.antiReplay.clear();
                state.outgoingSeqByScope.clear();
                state.pendingPollVotes.clear();
                state.messagesByChat.clear();
                state.unreadByChat.clear();
                state.authFailed = false;
                state.attempt = 0;
                state.activeChat = state.contacts[0]
                    ? { type: 'direct', id: state.contacts[0].dropId }
                    : state.groups[0] ? { type: 'group', id: state.groups[0].id } : null;
                renderIdentity();
                renderPeerAndHeader();
                renderMessages(true);
                connect();
                $('backup-modal').classList.add('hidden');
                log(`[BACKUP] Restored identity + ${state.contacts.length} contact(s) + ${state.groups.length} group(s).`, 'success');
            }
        } catch (e) {
            err.textContent = e.message || 'Backup error';
            err.classList.remove('hidden');
        }
    }

    // ------------------------------------------------------------------ attachments & PTT

    function clearAttachment() {
        state.attachment = null;
        $('attachment-bar')?.classList.add('hidden');
        if ($('media-file-input')) $('media-file-input').value = '';
        if ($('attachment-protected-toggle')) $('attachment-protected-toggle').checked = false;
    }

    function renderScheduledQueueBar() {
        const bar = $('scheduled-queue-bar');
        if (!bar) return;
        bar.textContent = '';
        const currentId = activeChatId();
        const items = currentId ? state.scheduledMessages.filter((item) => item.chatId === currentId) : [];
        if (items.length === 0) {
            bar.classList.add('hidden');
            return;
        }
        const s = getStrings(state.lang);
        bar.classList.remove('hidden');
        for (const item of items) {
            const row = doc.createElement('div');
            row.className = 'scheduled-queue-item';
            const label = doc.createElement('span');
            const eta = new Date(item.scheduledAtMs).toLocaleTimeString();
            label.textContent = `${s.scheduleQueueTitle}: "${item.text.slice(0, 36)}" · ${eta}`;
            const actions = doc.createElement('div');
            actions.className = 'row compact';
            const sendNowBtn = doc.createElement('button');
            sendNowBtn.type = 'button';
            sendNowBtn.className = 'btn small ghost';
            sendNowBtn.textContent = s.scheduleSendNowBtn;
            sendNowBtn.addEventListener('click', () => {
                state.scheduledMessages = state.scheduledMessages.filter((x) => x.id !== item.id);
                renderScheduledQueueBar();
                void dispatchScheduledItem(item);
            });
            const cancelBtn = doc.createElement('button');
            cancelBtn.type = 'button';
            cancelBtn.className = 'link-btn';
            cancelBtn.textContent = s.cancel;
            cancelBtn.addEventListener('click', () => {
                state.scheduledMessages = state.scheduledMessages.filter((x) => x.id !== item.id);
                renderScheduledQueueBar();
            });
            actions.append(sendNowBtn, cancelBtn);
            row.append(label, actions);
            bar.appendChild(row);
        }
    }

    async function dispatchScheduledItem(item) {
        if (!state.identity) return;
        const targetGroup = item.isGroup ? state.groups.find((g) => g.id === item.chatId) : null;
        const targetContact = !item.isGroup ? state.contacts.find((c) => c.dropId === item.chatId) : null;
        if (!targetGroup && !targetContact) return;
        const outScope = targetGroup ? `group:${targetGroup.id}` : targetContact.dropId;
        const textOpts = {
            senderAlias: state.userAlias || undefined,
            groupId: targetGroup ? targetGroup.id : undefined,
            to: targetGroup ? targetGroup.groupDropId : targetContact.dropId,
            ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
            replyTo: item.replyTo || undefined,
            seq: nextOutgoingSeq(outScope)
        };
        await queueSend(() => sendToActiveChat(core.buildText(item.text, textOpts), {
            group: targetGroup,
            contact: targetContact,
            chatId: item.chatId
        }));
    }

    function processDueScheduledMessages() {
        if (!state.identity || state.scheduledMessages.length === 0) return;
        const now = Date.now();
        const due = state.scheduledMessages.filter((item) => item.scheduledAtMs <= now);
        if (due.length === 0) return;
        const dueIds = new Set(due.map((d) => d.id));
        state.scheduledMessages = state.scheduledMessages.filter((item) => !dueIds.has(item.id));
        renderScheduledQueueBar();
        for (const item of due) {
            void dispatchScheduledItem(item).catch((err) => log(`[SCHEDULE] Failed to dispatch: ${err.message}`, 'error'));
        }
    }

    function openScheduleModal() {
        const text = ($('message-input')?.value || '').trim();
        if (!text) return;
        if (!state.identity || (!getActiveGroup() && !getActiveContact()?.dropId)) return;
        $('schedule-modal')?.classList.remove('hidden');
    }

    function submitScheduleModal(event) {
        event.preventDefault();
        const text = ($('message-input')?.value || '').trim();
        const activeGroup = getActiveGroup();
        const activeContact = getActiveContact();
        if (!text || (!activeGroup && !activeContact?.dropId)) {
            $('schedule-modal')?.classList.add('hidden');
            return;
        }
        const mins = Math.max(1, Math.min(10080, Number($('schedule-delay-input')?.value) || 15));
        const item = {
            id: `sched-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
            chatId: activeGroup ? activeGroup.id : activeContact.dropId,
            isGroup: Boolean(activeGroup),
            text,
            replyTo: state.replyToMsg ? (state.replyToMsg.payload?.msgId || state.replyToMsg.id) : null,
            scheduledAtMs: Date.now() + mins * 60_000
        };
        state.scheduledMessages.push(item);
        if ($('message-input')) $('message-input').value = '';
        state.replyToMsg = null;
        renderReplyBar();
        $('schedule-modal')?.classList.add('hidden');
        renderScheduledQueueBar();
        log(`[SCHEDULE] Queued message in RAM for +${mins} min.`, 'info');
    }

    async function handleFileSelected(event) {
        const file = event.target.files && event.target.files[0];
        if (!file) return;
        if (file.size > MAX_ATTACHMENT_BYTES) {
            log('Attachment is larger than 15 MB and was not added.', 'error');
            showPeerError('Attachment is larger than 15 MB.');
            event.target.value = '';
            return;
        }
        const bytes = new Uint8Array(await file.arrayBuffer());
        state.attachment = { filename: file.name, mimeType: file.type || 'application/octet-stream', bytes };
        $('attachment-name').textContent = file.name;
        $('attachment-size').textContent = `(${(file.size / 1024).toFixed(1)} KB)`;
        $('attachment-bar').classList.remove('hidden');
        showPeerError('');
    }

    let mediaRecorder = null;
    let audioChunks = [];
    let recTimerInterval = null;
    let recStartTime = 0;

    function showRecordingUI(isRecording) {
        const bar = $('recording-bar');
        const form = $('chat-form');
        if (isRecording) {
            bar?.classList.remove('hidden');
            form?.classList.add('hidden');
        } else {
            bar?.classList.add('hidden');
            form?.classList.remove('hidden');
            if (recTimerInterval) { win.clearInterval(recTimerInterval); recTimerInterval = null; }
        }
    }

    function updateRecTimer() {
        const elapsed = Math.floor((Date.now() - recStartTime) / 1000);
        const mm = String(Math.floor(elapsed / 60)).padStart(2, '0');
        const ss = String(elapsed % 60).padStart(2, '0');
        if ($('rec-timer')) $('rec-timer').textContent = `${mm}:${ss}`;
    }

    async function startRecording() {
        if (state.activeChat?.type === 'request' && !state.allowUnverifiedMessages) {
            log(getStrings(state.lang).requestReplyDisabled, 'warn');
            return;
        }
        const activeContact = getActiveContact();
        if (activeContact?.outgoingRequestPending && !activeContact.remoteAllowsUnverifiedMessages) {
            log(getStrings(state.lang).requestReplyDisabled, 'warn');
            return;
        }
        if (!getActiveGroup() && (!getActiveContact() || !getActiveContact().dropId)) {
            showPeerError('Save your peer\'s public key first. It must include a Drop-ID.');
            return;
        }
        const nav = win.navigator;
        if (!nav?.mediaDevices?.getUserMedia || typeof win.MediaRecorder === 'undefined') {
            log('Microphone recording is not supported in this browser.', 'error');
            return;
        }
        try {
            const stream = await nav.mediaDevices.getUserMedia({ audio: true });
            const MR = win.MediaRecorder;
            let mimeType = 'audio/webm;codecs=opus';
            let ext = 'webm';
            if (MR.isTypeSupported?.('audio/ogg;codecs=opus')) { mimeType = 'audio/ogg;codecs=opus'; ext = 'ogg'; }
            else if (MR.isTypeSupported?.('audio/mp4')) { mimeType = 'audio/mp4'; ext = 'm4a'; }
            mediaRecorder = new MR(stream, { mimeType, audioBitsPerSecond: 32000 });
            audioChunks = [];
            mediaRecorder.ondataavailable = (e) => { if (e.data && e.data.size > 0) audioChunks.push(e.data); };
            mediaRecorder.onstop = async () => {
                stream.getTracks().forEach((t) => t.stop());
                if (audioChunks.length === 0) return;
                const BlobClass = env.Blob || win.Blob;
                const blob = new BlobClass(audioChunks, { type: mimeType });
                if (blob.size < 500) { log('Voice note was too short.', 'warn'); return; }
                const bytes = new Uint8Array(await blob.arrayBuffer());
                const rawMime = mimeType.split(';')[0];
                const activeGroup = getActiveGroup();
                const currentContact = getActiveContact();
                const voiceScope = activeGroup ? `group:${activeGroup.id}` : currentContact?.dropId;
                const opts = {
                    senderAlias: state.userAlias || undefined,
                    groupId: activeGroup ? activeGroup.id : undefined,
                    to: activeGroup ? activeGroup.groupDropId : currentContact?.dropId,
                    ttlSeconds: state.ttlSeconds > 0 ? state.ttlSeconds : undefined,
                    allowSave: false,
                    seq: nextOutgoingSeq(voiceScope)
                };
                await queueSend(() => sendToActiveChat(core.buildMedia(rawMime, `voice_${Date.now()}.${ext}`, bytes, opts)));
            };
            mediaRecorder.start(200);
            recStartTime = Date.now();
            showRecordingUI(true);
            updateRecTimer();
            recTimerInterval = win.setInterval(updateRecTimer, 200);
        } catch (err) {
            log(`Microphone error: ${err.message}`, 'error');
        }
    }

    function cancelRecording() {
        if (mediaRecorder && mediaRecorder.state !== 'inactive') {
            audioChunks = [];
            mediaRecorder.ondataavailable = null;
            mediaRecorder.onstop = null;
            try { mediaRecorder.stream?.getTracks().forEach((t) => t.stop()); mediaRecorder.stop(); } catch (_) {}
        }
        showRecordingUI(false);
    }

    function stopAndSendRecording() {
        if (mediaRecorder && mediaRecorder.state !== 'inactive') mediaRecorder.stop();
        showRecordingUI(false);
    }

    // ------------------------------------------------------------------ identity / peer actions

    async function newIdentity() {
        log('Generating an Ed25519 + X25519 identity...', 'info');
        try {
            const identity = await core.generateIdentity();
            if (state.disposed) return;
            state.identity = identity;
            state.authFailed = false;
            state.attempt = 0;
            state.seen.clear();
            state.seenNonces.clear();
            state.antiReplay.clear();
            state.contactRequestReplay.clear();
            state.outgoingSeqByScope.clear();
            state.relayInfo = null;
            renderIdentity();
            log('Identity ready. Share your public key or Contact Card with your peer.', 'success');
            connect();
        } catch (e) {
            log(`Key generation failed: ${e.message}`, 'error');
        }
    }

    async function savePeerKey() {
        showPeerError('');
        try {
            const info = await core.parsePeerInput($('peer-key-input').value);
            if (state.identity && info.dropId === state.identity.dropId) {
                $('peer-key-input').value = '';
                openSelfChat();
                return;
            }
            if (!info.dropId) {
                state.peer = info;
                showPeerError('This key has no Drop-ID, so you cannot send to it.');
                log('Peer key saved without a Drop-ID.', 'warn');
                return;
            }
            const keyChanged = registerContact(info);
            $('peer-key-input').value = '';
            selectChat('direct', info.dropId);
            if (keyChanged) {
                log(`[WARNING] Key fingerprint changed for ${info.alias}! Verify Safety Code.`, 'warn');
            } else {
                log(`Peer saved (${info.alias} · ${info.fingerprint.slice(0, 8)}...).`, 'success');
            }
        } catch (e) {
            showPeerError(`Could not use this key: ${e.message}`);
        }
    }

    async function openSafetyModal() {
        const modal = $('safety-modal');
        const digits = $('safety-code-digits');
        const peer = getActiveContact();
        const verifyRow = $('safety-verify-row');
        const verifyCb = $('safety-verify-checkbox');
        if (!state.identity || !peer) {
            digits.textContent = 'Save your peer\'s key first.';
            verifyRow?.classList.add('hidden');
            modal?.classList.remove('hidden');
            return;
        }
        const canVerify = !peer.isSelfChat && !peer.isMessageRequest;
        verifyRow?.classList.toggle('hidden', !canVerify);
        if (verifyCb) verifyCb.checked = Boolean(peer.verified);
        digits.textContent = '...';
        modal?.classList.remove('hidden');
        digits.textContent = await core.safetyCode(state.identity.fingerprint, peer.fingerprint);
    }

    // ------------------------------------------------------------------ rendezvous pairing (5-min link / code)

    function clearRendezvousTimer() {
        if (state.rvCountdownTimer) {
            win.clearInterval(state.rvCountdownTimer);
            state.rvCountdownTimer = null;
        }
        state.rvExpiresAt = 0;
    }

    function showPairError(msg) {
        const box = $('pair-error');
        if (!box) return;
        box.textContent = msg || '';
        box.classList.toggle('hidden', !msg);
    }

    function switchPairMode(mode) {
        showPairError('');
        $('pair-tab-create')?.classList.toggle('active', mode === 'create');
        $('pair-tab-redeem')?.classList.toggle('active', mode === 'redeem');
        $('pair-create-panel')?.classList.toggle('hidden', mode !== 'create');
        $('pair-redeem-panel')?.classList.toggle('hidden', mode !== 'redeem');
        $('pair-preview-panel')?.classList.toggle('hidden', mode !== 'preview');
    }

    function openPairModal(mode = 'create') {
        switchPairMode(mode);
        $('pair-modal')?.classList.remove('hidden');
    }

    async function sendSignedContactRequest(contact) {
        if (!state.identity || !contact) return;
        const saved = state.contacts.find((candidate) => candidate.dropId === contact.dropId);
        if (saved) {
            saved.outgoingRequestPending = true;
            saved.remoteAllowsUnverifiedMessages = false;
        }
        const bytes = core.buildContactRequest({
            alias: state.userAlias || `Peer ${state.identity.fingerprint.slice(0, 6)}`,
            dropId: state.identity.dropId,
            fingerprint: state.identity.fingerprint,
            publicKeyArmored: state.identity.publicKeyArmored,
            avatarBase64: undefined,
            avatarHash: undefined,
            senderAlias: state.userAlias || undefined,
            to: contact.dropId,
            seq: nextOutgoingSeq(contact.dropId)
        });
        renderPeerAndHeader();
        await queueSend(() => encryptAndPostDirect(contact, bytes));
    }

    async function sendContactPolicy(contact, policy) {
        if (!state.identity || !contact?.dropId) return;
        try {
            const bytes = core.buildProfileUpdate({
                contactPolicy: policy,
                policyForDropId: contact.dropId,
                to: contact.dropId,
                seq: nextOutgoingSeq(contact.dropId)
            });
            await queueSend(() => encryptAndPostDirect(contact, bytes));
        } catch (error) {
            log(`[PAIR] Could not send contact policy: ${error.message}`, 'error');
        }
    }

    async function generateRendezvousInvite() {
        showPairError('');
        if (!state.identity) { showPairError('Generate an identity first.'); return; }
        try {
            const code = core.generateRendezvousCode();
            const card = core.encodeContactCard({
                alias: state.userAlias || `Peer ${state.identity.fingerprint.slice(0, 6)}`,
                dropId: state.identity.dropId,
                fingerprint: state.identity.fingerprint,
                publicKeyArmored: state.identity.publicKeyArmored
            });
            const { slotId, sealedBlob } = await core.sealRendezvousCard(code, card);
            const r = await api('POST', '/api/v2/rendezvous', {
                body: { slotId, sealedBlob, ttlSeconds: 300 }
            });
            if (!r.ok) throw new Error(r.json?.error || `HTTP ${r.status}`);

            const link = `https://www.owly.software/#pair=${encodeURIComponent(code)}`;
            if ($('rv-code-display')) $('rv-code-display').textContent = code;
            if ($('rv-link-display')) $('rv-link-display').value = link;
            const qrBox = $('rv-qr-box');
            if (qrBox) {
                while (qrBox.firstChild) qrBox.removeChild(qrBox.firstChild);
                qrBox.appendChild(createQrSvgElement(doc, link, { sizePx: 184 }));
                qrBox.classList.remove('hidden');
            }
            $('rv-result-box')?.classList.remove('hidden');

            clearRendezvousTimer();
            state.rvExpiresAt = r.json?.expiresAt || (Date.now() + 300 * 1000);
            const updateCountdown = () => {
                const rem = Math.max(0, Math.ceil((state.rvExpiresAt - Date.now()) / 1000));
                const mins = Math.floor(rem / 60);
                const secs = String(rem % 60).padStart(2, '0');
                if ($('rv-countdown')) {
                    $('rv-countdown').textContent = rem > 0
                        ? `Expires in ${mins}:${secs} · One-time use`
                        : 'Code expired. Generate a new one.';
                }
                if (rem <= 0) clearRendezvousTimer();
            };
            updateCountdown();
            state.rvCountdownTimer = win.setInterval(updateCountdown, 1000);
            log(`[PAIR] Generated 5-minute rendezvous link (${code}).`, 'success');
        } catch (e) {
            showPairError(e.message);
        }
    }

    async function redeemRendezvousInput(rawInput) {
        showPairError('');
        if (!state.identity) { showPairError('Identity not ready yet.'); return; }
        try {
            const canonical = core.extractRendezvousCode(rawInput);
            const formatted = `${canonical.slice(0, 5)}-${canonical.slice(5)}`;
            const slotIdV2 = await core.deriveRendezvousSlotIdV2(canonical);
            let r = await api('GET', `/api/v2/rendezvous/${slotIdV2}`);
            if (r.status === 404) {
                const slotIdV1 = await core.deriveRendezvousSlotId(canonical);
                r = await api('GET', `/api/v2/rendezvous/${slotIdV1}`);
            }
            if (!r.ok || !r.json?.sealedBlob) {
                throw new Error(r.json?.error || 'Invite link/code not found, expired, or already used.');
            }
            const peerInfo = await core.openRendezvousCard(canonical, r.json.sealedBlob);
            if (peerInfo.dropId === state.identity.dropId) {
                throw new Error('Cannot pair with your own identity.');
            }
            state.pendingPairInvite = { code: formatted, peerInfo };
            if ($('pair-preview-meta')) {
                $('pair-preview-meta').textContent = `${peerInfo.alias}\nFP: ${groupFingerprint(peerInfo.fingerprint)}\nDrop-ID: ${peerInfo.dropId.slice(0, 16)}...`;
            }
            if ($('pair-open-app-link')) {
                $('pair-open-app-link').href = `ghostkey://pair?c=${encodeURIComponent(formatted)}`;
            }
            switchPairMode('preview');
            $('pair-modal')?.classList.remove('hidden');
        } catch (e) {
            showPairError(e.message);
        }
    }

    async function confirmPairPreview(accepted) {
        const pending = state.pendingPairInvite;
        state.pendingPairInvite = null;
        if (!accepted || !pending) {
            $('pair-modal')?.classList.add('hidden');
            return;
        }
        const info = pending.peerInfo;
        const keyChanged = registerContact(info);
        selectChat('direct', info.dropId);
        $('pair-modal')?.classList.add('hidden');
        if ($('rv-input')) $('rv-input').value = '';
        const saved = state.contacts.find((c) => c.dropId === info.dropId);
        if (saved) await sendSignedContactRequest(saved);
        log(`[PAIR] Paired with ${info.alias} and sent signed contact request${keyChanged ? ' (key changed!)' : ''}.`, keyChanged ? 'warn' : 'success');
    }

    function applyRelayImportFromInput(rawInput, { asBackup = false, silentOnEmpty = false } = {}) {
        const trimmed = String(rawInput || '').trim();
        if (!trimmed) {
            if (asBackup) {
                state.backupRelayUrl = '';
                renderRelayTrustModal();
                log('[RELAY] Backup relay cleared.', 'info');
                return true;
            }
            if (!silentOnEmpty) {
                log('[RELAY] Enter a relay URL, .onion address, ghostkey://relay link, or owly.software/#relay link.', 'error');
            }
            return false;
        }
        const URLCtor = env.URL || win.URL;
        const imported = parseRelayImportInput(trimmed, URLCtor);
        const primary = imported ? imported.primaryUrl : '';
        if (!primary) {
            log(asBackup
                ? '[RELAY] Invalid Backup Relay URL or relay link.'
                : '[RELAY] Invalid Primary Relay URL or relay link (expected .onion, https://, loopback, or ghostkey://relay).', 'error');
            return false;
        }
        if (asBackup) {
            state.backupRelayUrl = primary;
            if ($('backup-relay-input')) $('backup-relay-input').value = primary;
            renderRelayTrustModal();
            log(`[RELAY] Backup relay set to ${primary}.`, 'info');
            if (state.identity && !state.disposed) connect();
            return true;
        }
        state.relayApiUrl = primary;
        state.activeRelayUrl = primary;
        if ($('relay-api-input')) $('relay-api-input').value = primary;
        if (imported?.backupUrl && imported.backupUrl !== primary) {
            state.backupRelayUrl = imported.backupUrl;
            if ($('backup-relay-input')) $('backup-relay-input').value = imported.backupUrl;
        }
        state.relayInfo = null;
        renderRelayTrustModal();
        void refreshRelayInfo(primary);
        const labelSuffix = imported?.label ? ` (${imported.label})` : '';
        log(`[RELAY] Primary relay endpoint updated to ${primary}${labelSuffix}. Reconnecting...`, 'info');
        if (state.identity && !state.disposed) connect();
        return true;
    }

    function checkUrlPairHash() {
        const hash = win.location?.hash || '';
        if (!hash) return;
        if (hash.includes('relay=')) {
            const syntheticUniversal = `https://www.owly.software/${hash.startsWith('#') ? hash : '#' + hash}`;
            try {
                if (win.history?.replaceState) {
                    win.history.replaceState(null, '', (win.location.pathname || '/') + (win.location.search || ''));
                }
            } catch (_) {}
            const URLCtor = env.URL || win.URL;
            const imported = parseRelayImportInput(syntheticUniversal, URLCtor);
            if (!imported?.primaryUrl) {
                log('[RELAY] Ignored invalid relay link in URL fragment.', 'warn');
                return;
            }
            if ($('relay-api-input')) $('relay-api-input').value = imported.primaryUrl;
            const confirmFn = env.confirm || (typeof win.confirm === 'function' ? win.confirm.bind(win) : () => false);
            const labelInfo = imported.label ? ` (${imported.label})` : '';
            if (confirmFn(`Switch your active GhostKey relay to ${imported.primaryUrl}${labelInfo}?`)) {
                applyRelayImportFromInput(syntheticUniversal);
            } else {
                log(`[RELAY] Staged relay import (${imported.primaryUrl}) without connecting.`, 'info');
            }
            return;
        }
        if (!hash.includes('pair=')) return;
        const match = /pair=([0-9A-Za-z-]+)/i.exec(hash);
        try {
            if (win.history?.replaceState) {
                win.history.replaceState(null, '', (win.location.pathname || '/') + (win.location.search || ''));
            }
        } catch (_) {}
        if (match && match[1]) {
            openPairModal('redeem');
            redeemRendezvousInput(match[1]);
        }
    }

    async function copyTextFeedback(btnId, text, defaultLabel) {
        const btn = $(btnId);
        try { await win.navigator.clipboard.writeText(text); } catch (_) {}
        if (btn) {
            btn.textContent = getStrings(state.lang).copied;
            win.setTimeout(() => { btn.textContent = defaultLabel; }, 1800);
        }
    }

    function wipeSession() {
        cancelRecording();
        if (state.reconnectTimer) { win.clearTimeout(state.reconnectTimer); state.reconnectTimer = null; }
        closeSocketOnly();
        state.identity = null;
        state.userAlias = '';
        state.myAvatarBase64 = null;
        state.myAvatarHash = null;
        state.peer = null;
        state.contacts = [];
        state.contactRequests = [];
        state.allowUnverifiedMessages = false;
        state.groups = [];
        state.activeChat = null;
        state.messagesByChat.clear();
        state.unreadByChat.clear();
        state.seen.clear();
        state.seenNonces.clear();
        state.antiReplay.clear();
        state.contactRequestReplay.clear();
        state.outgoingSeqByScope.clear();
        state.relayInfo = null;
        state.attachment = null;
        state.replyToMsg = null;
        state.pendingPairInvite = null;
        state.chatFolders = [];
        state.activeFolder = 'all';
        state.chatListSearch = '';
        state.inChatSearchOpen = false;
        state.inChatSearchQuery = '';
        state.dismissedVerifyBannerIds.clear();
        state.scheduledMessages = [];
        clearRendezvousTimer();
        state.authFailed = false;
        revokeBlobUrls();
        if ($('peer-key-input')) $('peer-key-input').value = '';
        if ($('chat-list-search')) $('chat-list-search').value = '';
        if ($('in-chat-search-input')) $('in-chat-search-input').value = '';
        $('in-chat-search-bar')?.classList.add('hidden');
        if ($('logs-container')) $('logs-container').textContent = '';
        $('pair-modal')?.classList.add('hidden');
        $('folder-modal')?.classList.add('hidden');
        $('schedule-modal')?.classList.add('hidden');
        $('rv-result-box')?.classList.add('hidden');
        clearAttachment();
        renderReplyBar();
        renderScheduledQueueBar();
        renderContactRequests();
        showPeerError('');
        applyThemeAndLang();
        renderIdentity();
        renderPeerAndHeader();
        renderMessages(true);
        setStatus('WIPED');
        log('Keys, contacts, groups and messages dropped from RAM.', 'warn');
    }

    function onNewIdentityClick() {
        const confirmFn = env.confirm || win.confirm.bind(win);
        if (state.identity && !confirmFn('Create a new identity? Your peers will need your new public key.')) return;
        state.messagesByChat.clear();
        state.unreadByChat.clear();
        state.pendingPollVotes.clear();
        renderMessages(true);
        newIdentity();
    }

    // ------------------------------------------------------------------ notifications

    let titleBlinkTimer = null;
    let unreadTitleCount = 0;
    const originalTitle = doc.title || 'GhostKey';

    function playIncomingChime() {
        try {
            const AudioContext = win.AudioContext || win.webkitAudioContext;
            if (!AudioContext) return;
            const ctx = new AudioContext();
            const now = ctx.currentTime;
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(587.33, now);
            osc.frequency.setValueAtTime(880, now + 0.08);
            gain.gain.setValueAtTime(0.15, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.35);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.35);
            osc.onended = () => { try { ctx.close(); } catch (_) {} };
        } catch (_) {}
    }

    function notifyIncoming(payload) {
        if (isAuxiliaryPayload(payload)) return;
        if (doc.visibilityState !== 'visible') {
            playIncomingChime();
            unreadTitleCount++;
            if (titleBlinkTimer) win.clearInterval(titleBlinkTimer);
            let toggle = false;
            titleBlinkTimer = win.setInterval(() => {
                if (doc.visibilityState === 'visible') {
                    win.clearInterval(titleBlinkTimer);
                    titleBlinkTimer = null;
                    unreadTitleCount = 0;
                    doc.title = originalTitle;
                    return;
                }
                doc.title = toggle ? `(${unreadTitleCount}) New encrypted message` : 'GhostKey';
                toggle = !toggle;
            }, 900);
        }
        if (typeof win !== 'undefined' && 'Notification' in win && win.Notification.permission === 'granted' && doc.visibilityState !== 'visible') {
            try {
                const n = new win.Notification('GhostKey', { body: 'New encrypted message received', tag: 'ghostkey-incoming', renotify: true });
                n.onclick = () => { win.focus(); n.close(); };
            } catch (_) {}
        }
    }

    function updateNotifBtn() {
        const btn = $('notif-btn');
        if (!btn) return;
        const perm = win.Notification?.permission;
        btn.textContent = perm === 'granted' ? 'Alerts ON' : 'Alerts';
    }

    async function toggleNotifications() {
        if (!('Notification' in win)) return;
        if (win.Notification.permission === 'default') {
            try { await win.Notification.requestPermission(); updateNotifBtn(); } catch (_) {}
        }
    }

    // ------------------------------------------------------------------ wiring

    on('chat-form', 'submit', handleSend);
    on('attach-btn', 'click', () => $('media-file-input')?.click());
    on('media-file-input', 'change', handleFileSelected);
    on('poll-btn', 'click', openPollModal);
    on('poll-form', 'submit', handlePollSubmit);
    on('poll-close', 'click', closePollModal);
    on('poll-cancel', 'click', closePollModal);
    on('poll-add-option', 'click', () => {
        const values = Array.from(doc.querySelectorAll('.poll-option-input')).map((input) => input.value);
        if (values.length < 10) renderPollOptions([...values, ''], values.length);
    });
    on('attachment-clear', 'click', clearAttachment);
    on('reply-clear', 'click', () => { state.replyToMsg = null; renderReplyBar(); });
    on('ptt-btn', 'click', startRecording);
    on('cancel-rec-btn', 'click', cancelRecording);
    on('stop-send-rec-btn', 'click', stopAndSendRecording);
    on('save-peer-btn', 'click', savePeerKey);
    on('self-chat-btn', 'click', openSelfChat);
    on('allow-unverified-messages', 'change', (event) => {
        state.allowUnverifiedMessages = Boolean(event.target.checked);
        for (const request of state.contactRequests) {
            void sendContactPolicy(request, state.allowUnverifiedMessages ? 'allow' : 'deny');
        }
        renderPeerAndHeader();
        renderMessageRequestInbox();
    });
    on('message-request-accept', 'click', () => {
        if (state.activeChat?.type === 'request') acceptContactRequest(state.activeChat.id);
    });
    on('message-request-decline', 'click', () => {
        if (state.activeChat?.type === 'request') declineContactRequest(state.activeChat.id);
    });
    on('quick-pair-btn', 'click', () => openPairModal('create'));
    on('pair-close', 'click', () => { state.pendingPairInvite = null; $('pair-modal')?.classList.add('hidden'); });
    on('pair-tab-create', 'click', () => switchPairMode('create'));
    on('pair-tab-redeem', 'click', () => switchPairMode('redeem'));
    on('rv-generate-btn', 'click', generateRendezvousInvite);
    on('rv-copy-link-btn', 'click', () => copyTextFeedback('rv-copy-link-btn', $('rv-link-display')?.value || '', 'Copy Link'));
    on('rv-copy-code-btn', 'click', () => copyTextFeedback('rv-copy-code-btn', $('rv-code-display')?.textContent || '', 'Copy Code'));
    on('rv-redeem-btn', 'click', () => redeemRendezvousInput($('rv-input')?.value || ''));
    on('pair-preview-accept', 'click', () => confirmPairPreview(true));
    on('pair-preview-decline', 'click', () => confirmPairPreview(false));
    on('identity-qr-btn', 'click', () => {
        openPairModal('create');
        if (state.identity && state.rvExpiresAt <= Date.now()) {
            void generateRendezvousInvite();
        }
    });
    on('copy-key-btn', 'click', () => state.identity && copyTextFeedback('copy-key-btn', state.identity.publicKeyArmored, getStrings(state.lang).copyKey));
    on('copy-card-btn', 'click', () => {
        if (!state.identity) return;
        const card = core.encodeContactCard({
            alias: state.userAlias || `Peer ${state.identity.fingerprint.slice(0, 6)}`,
            dropId: state.identity.dropId,
            fingerprint: state.identity.fingerprint,
            publicKeyArmored: state.identity.publicKeyArmored
        });
        copyTextFeedback('copy-card-btn', card, getStrings(state.lang).copyCard);
    });
    on('new-identity-btn', 'click', onNewIdentityClick);
    on('panic-btn', 'click', wipeSession);
    on('safety-btn', 'click', openSafetyModal);
    on('safety-close-x', 'click', () => $('safety-modal').classList.add('hidden'));
    on('safety-verify-checkbox', 'change', (e) => {
        const peer = getActiveContact();
        if (peer && !peer.isSelfChat && !peer.isMessageRequest) {
            setContactVerified(peer.dropId, Boolean(e.target.checked));
        }
    });
    on('key-warning-verify-btn', 'click', openSafetyModal);
    on('key-warning-ack-btn', 'click', () => {
        const peer = getActiveContact();
        if (peer && !peer.isSelfChat && !peer.isMessageRequest) clearKeyChangedWarning(peer.dropId);
    });
    on('unverified-verify-btn', 'click', openSafetyModal);
    on('unverified-dismiss-btn', 'click', () => {
        const active = getActiveContact();
        if (active?.dropId) {
            state.dismissedVerifyBannerIds.add(active.dropId);
            renderPeerAndHeader();
        }
    });
    for (const navTabId of ['nav-tab-chats', 'nav-tab-identity', 'nav-tab-settings', 'nav-tab-logs']) {
        on(navTabId, 'click', (e) => switchNav(e.currentTarget?.dataset?.nav || 'chats'));
    }
    on('mobile-back-btn', 'click', () => {
        doc.body?.classList?.remove('mobile-chat-open');
        doc.body?.classList?.remove('mobile-logs-open');
    });
    on('chat-list-search', 'input', (e) => {
        state.chatListSearch = e.target.value || '';
        renderChatList();
    });
    on('chat-search-btn', 'click', () => {
        state.inChatSearchOpen = !state.inChatSearchOpen;
        $('in-chat-search-bar')?.classList.toggle('hidden', !state.inChatSearchOpen);
        if (state.inChatSearchOpen) $('in-chat-search-input')?.focus();
        else {
            state.inChatSearchQuery = '';
            if ($('in-chat-search-input')) $('in-chat-search-input').value = '';
            renderMessages(false);
        }
    });
    on('in-chat-search-input', 'input', (e) => {
        state.inChatSearchQuery = e.target.value || '';
        renderMessages(false);
    });
    on('in-chat-search-close', 'click', () => {
        state.inChatSearchOpen = false;
        state.inChatSearchQuery = '';
        if ($('in-chat-search-input')) $('in-chat-search-input').value = '';
        $('in-chat-search-bar')?.classList.add('hidden');
        renderMessages(false);
    });
    on('font-size-select', 'change', (e) => {
        state.fontSize = e.target.value || 'default';
        applyThemeAndLang();
    });
    on('system-font-toggle', 'change', (e) => {
        state.useSystemFont = Boolean(e.target.checked);
        applyThemeAndLang();
    });
    on('quick-reactions-apply-btn', 'click', () => {
        const raw = ($('quick-reactions-input')?.value || '').trim();
        const tokens = raw.split(/\s+/).map((t) => t.trim()).filter((t) => t && t.length <= 16);
        const deduped = [...new Set(tokens)].slice(0, 12);
        if (deduped.length > 0) {
            state.quickReactions = deduped;
            if ($('quick-reactions-input')) $('quick-reactions-input').value = deduped.join(' ');
            renderMessages(false);
        }
    });
    on('quick-reactions-reset-btn', 'click', () => {
        state.quickReactions = [...QUICK_REACTIONS];
        if ($('quick-reactions-input')) $('quick-reactions-input').value = state.quickReactions.join(' ');
        renderMessages(false);
    });
    on('saved-messages-toggle', 'change', (e) => {
        state.savedMessagesVisible = Boolean(e.target.checked);
        applyThemeAndLang();
    });
    on('avatar-privacy-select', 'change', (e) => {
        state.avatarPrivacyMode = e.target.value === 'nobody' ? 'nobody' : 'all_verified';
        if (state.identity && state.contacts.length > 0) void broadcastProfile();
    });
    on('folder-form', 'submit', submitFolderModal);
    on('folder-modal-close', 'click', () => $('folder-modal')?.classList.add('hidden'));
    on('folder-delete-btn', 'click', () => {
        if (state.editingFolderId) {
            state.chatFolders = state.chatFolders.filter((f) => f.id !== state.editingFolderId);
            if (state.activeFolder === state.editingFolderId) state.activeFolder = 'all';
            state.editingFolderId = null;
        }
        $('folder-modal')?.classList.add('hidden');
        renderFolderTabs();
        renderChatList();
    });
    on('schedule-btn', 'click', openScheduleModal);
    on('schedule-modal-close', 'click', () => $('schedule-modal')?.classList.add('hidden'));
    on('schedule-form', 'submit', submitScheduleModal);
    doc.querySelectorAll('.schedule-preset-btn').forEach((btn) => {
        btn.addEventListener('click', () => {
            if ($('schedule-delay-input')) $('schedule-delay-input').value = btn.dataset.mins || '15';
        }, { signal: listeners.signal });
    });
    on('relay-trust-btn', 'click', openRelayTrustModal);
    on('untrusted-trust-btn', 'click', openRelayTrustModal);
    on('untrusted-dismiss-btn', 'click', () => {
        state.untrustedBannerDismissed = true;
        renderUntrustedWebBanner();
    });
    on('relay-trust-close-x', 'click', () => $('relay-trust-modal')?.classList.add('hidden'));
    on('relay-trust-refresh-btn', 'click', () => { void refreshRelayInfo(); });
    on('e2ee-receipts-toggle', 'change', (e) => {
        state.e2eeReceiptsEnabled = Boolean(e.target.checked);
    });
    on('split-routing-toggle', 'change', (e) => {
        state.splitRoutingEnabled = Boolean(e.target.checked);
    });
    const applyBackupRelay = () => {
        applyRelayImportFromInput($('backup-relay-input')?.value || '', { asBackup: true });
    };
    on('backup-relay-input', 'change', applyBackupRelay);
    on('relay-api-apply-btn', 'click', () => {
        applyRelayImportFromInput($('relay-api-input')?.value || '');
    });
    on('relay-api-input', 'keydown', (e) => {
        if (e.key === 'Enter') {
            e.preventDefault();
            applyRelayImportFromInput($('relay-api-input')?.value || '');
        }
    });
    on('new-group-btn', 'click', openCreateGroupModal);
    on('group-modal-close', 'click', () => $('group-modal').classList.add('hidden'));
    on('create-group-submit', 'click', submitCreateGroup);
    on('group-manage-btn', 'click', openGroupManageModal);
    on('group-manage-close', 'click', () => $('group-manage-modal').classList.add('hidden'));
    on('rotate-key-btn', 'click', rotateGroupKey);
    on('leave-group-btn', 'click', leaveActiveGroup);
    on('introduce-btn', 'click', openIntroduceModal);
    on('introduce-close', 'click', () => $('introduce-modal').classList.add('hidden'));
    on('introduce-submit', 'click', submitIntroduce);
    on('clear-both-btn', 'click', async () => {
        const active = getActiveContact();
        if (!active || !state.identity || getActiveGroup()) return;
        const confirmFn = env.confirm || win.confirm.bind(win);
        if (!confirmFn(`Clear chat history with ${active.alias} for BOTH sides?`)) return;
        state.messagesByChat.set(active.dropId, []);
        state.unreadByChat.set(active.dropId, 0);
        renderChatList();
        renderMessages(true);
        const bytes = core.buildClearChat({
            senderAlias: state.userAlias || undefined,
            to: active.dropId,
            seq: nextOutgoingSeq(active.dropId)
        });
        await queueSend(() => encryptAndPostDirect(active, bytes));
        log(`[CHAT] Cleared chat with ${active.alias} for both sides.`, 'warn');
    });
    on('export-backup-btn', 'click', () => openBackupModal('export'));
    on('import-backup-btn', 'click', () => openBackupModal('import'));
    on('backup-close', 'click', () => $('backup-modal').classList.add('hidden'));
    on('backup-submit', 'click', submitBackup);
    on('avatar-pick-btn', 'click', () => $('avatar-file-input')?.click());
    on('avatar-file-input', 'change', handleAvatarPicked);
    on('broadcast-profile-btn', 'click', broadcastProfile);
    on('my-alias-input', 'input', (e) => { state.userAlias = core.sanitizeAlias(e.target.value); });
    on('ttl-select', 'change', (e) => { state.ttlSeconds = Number(e.target.value) || 0; });
    on('theme-btn', 'click', () => {
        state.themeMode = state.theme === 'dark' ? 'light' : 'dark';
        state.theme = state.themeMode;
        applyThemeAndLang();
    });
    on('theme-mode-select', 'change', (e) => {
        const mode = e.target.value;
        state.themeMode = ['system', 'light', 'dark'].includes(mode) ? mode : 'system';
        applyThemeAndLang();
    });
    on('new-chat-btn', 'click', () => $('new-chat-modal')?.classList.remove('hidden'));
    on('new-chat-close', 'click', () => $('new-chat-modal')?.classList.add('hidden'));
    on('new-chat-modal', 'click', (e) => { if (e.target?.id === 'new-chat-modal') $('new-chat-modal').classList.add('hidden'); });
    on('welcome-add-contact-btn', 'click', () => $('new-chat-modal')?.classList.remove('hidden'));
    on('welcome-quick-pair-btn', 'click', () => openPairModal('create'));
    on('welcome-identity-btn', 'click', () => switchNav('identity'));
    on('identity-back-btn', 'click', () => switchNav('chats'));
    on('settings-back-btn', 'click', () => {
        if (state.settingsSubpage !== 'hub') openSettingsSubpage('hub');
        else switchNav('chats');
    });
    on('settings-nav-appearance', 'click', () => openSettingsSubpage('appearance'));
    on('settings-nav-privacy', 'click', () => openSettingsSubpage('privacy'));
    on('settings-nav-network', 'click', () => openSettingsSubpage('network'));
    on('settings-nav-backup', 'click', () => switchNav('identity'));
    on('settings-nav-about', 'click', openRelayTrustModal);
    on('close-logs-btn', 'click', () => {
        state.logsCollapsed = true;
        $('layout')?.classList.add('logs-collapsed');
        doc.body?.classList?.remove('mobile-logs-open');
    });
    on('chat-more-btn', 'click', (e) => {
        e.stopPropagation();
        const menu = $('chat-more-menu');
        const opening = menu?.classList.contains('hidden');
        closePopovers();
        if (opening && menu) {
            menu.classList.remove('hidden');
            $('chat-more-btn')?.setAttribute('aria-expanded', 'true');
        }
    });
    on('composer-plus-btn', 'click', (e) => {
        e.stopPropagation();
        const menu = $('composer-plus-menu');
        const opening = menu?.classList.contains('hidden');
        closePopovers();
        if (opening && menu) {
            menu.classList.remove('hidden');
            $('composer-plus-btn')?.setAttribute('aria-expanded', 'true');
        }
    });
    on('attach-btn', 'click', closePopovers);
    on('poll-btn', 'click', closePopovers);
    on('schedule-btn', 'click', closePopovers);
    on('introduce-btn', 'click', closePopovers);
    on('group-manage-btn', 'click', closePopovers);
    on('clear-both-btn', 'click', closePopovers);
    on('notif-btn', 'click', closePopovers);
    on('lightbox-close', 'click', closeLightbox);
    on('lightbox-modal', 'click', (e) => { if (e.target?.id === 'lightbox-modal') closeLightbox(); });
    on('quick-pair-btn', 'click', () => $('new-chat-modal')?.classList.add('hidden'));
    on('lang-btn', 'click', () => { state.lang = state.lang === 'ar' ? 'en' : 'ar'; applyThemeAndLang(); renderPeerAndHeader(); renderMessages(false); });
    on('privacy-btn', 'click', () => {
        state.privacyShield = !state.privacyShield;
        if (!state.privacyShield) $('privacy-veil')?.classList.add('hidden');
        applyThemeAndLang();
    });
    on('toggle-logs-btn', 'click', () => { state.logsCollapsed = !state.logsCollapsed; $('layout')?.classList.toggle('logs-collapsed', state.logsCollapsed); });
    on('clear-logs-btn', 'click', () => { if ($('logs-container')) $('logs-container').textContent = ''; });
    on('notif-btn', 'click', toggleNotifications);

    const setPrivacyVeil = (show) => {
        if (!state.privacyShield) return;
        $('privacy-veil')?.classList.toggle('hidden', !show);
    };
    if (win.addEventListener) {
        win.addEventListener('blur', () => setPrivacyVeil(true), { signal: listeners.signal });
        win.addEventListener('focus', () => setPrivacyVeil(false), { signal: listeners.signal });
        win.addEventListener('hashchange', checkUrlPairHash, { signal: listeners.signal });
    }
    if (doc.addEventListener) {
        doc.addEventListener('click', (e) => {
            if (!e.target?.closest?.('.overflow-wrap')) closePopovers();
        }, { signal: listeners.signal });
        doc.addEventListener('keydown', (e) => {
            const k = (e.key || '').toLowerCase();
            if (e.key === 'Escape') {
                closePopovers();
                closeLightbox();
                ['new-chat-modal', 'folder-modal', 'schedule-modal', 'poll-modal', 'safety-modal', 'group-modal', 'group-manage-modal', 'introduce-modal', 'pair-modal', 'backup-modal', 'relay-trust-modal'].forEach((id) => {
                    $(id)?.classList.add('hidden');
                });
                return;
            }
            if ((e.ctrlKey || e.metaKey) && k === 'k') {
                e.preventDefault();
                switchNav('chats');
                $('chat-list-search')?.focus();
                return;
            }
            if (!state.privacyShield) return;
            if (((e.ctrlKey || e.metaKey) && (k === 'p' || k === 's')) || e.key === 'PrintScreen') {
                e.preventDefault();
                setPrivacyVeil(true);
                log('[SHIELD] Capture/print shortcut blocked; tab veiled. Note: OS screenshots require Android app (FLAG_SECURE).', 'warn');
                if (e.key === 'PrintScreen' && win.navigator?.clipboard?.writeText) {
                    win.navigator.clipboard.writeText('').catch(() => {});
                }
            }
        }, { signal: listeners.signal });
        doc.addEventListener('visibilitychange', () => {
            setPrivacyVeil(doc.visibilityState !== 'visible');
            if (doc.visibilityState === 'visible' && titleBlinkTimer) {
                win.clearInterval(titleBlinkTimer);
                titleBlinkTimer = null;
                unreadTitleCount = 0;
                doc.title = originalTitle;
            }
        }, { signal: listeners.signal });
    }

    const reaperInterval = win.setInterval(() => {
        const now = Date.now();
        let activeChanged = false;
        const currentId = activeChatId();
        for (const [chatId, list] of state.messagesByChat.entries()) {
            const filtered = list.filter((m) => {
                const ttl = m.payload?.ttl;
                return !(ttl && typeof ttl === 'number' && (now - m.timestamp) >= (ttl * 1000));
            });
            if (filtered.length !== list.length) {
                state.messagesByChat.set(chatId, filtered);
                if (chatId === currentId) activeChanged = true;
            }
        }
        if (activeChanged) renderMessages(false);
        processDueScheduledMessages();
    }, 1000);

    applyThemeAndLang();
    renderMessages(true);
    renderPeerAndHeader();
    updateNotifBtn();
    setStatus('OFFLINE');
    const ready = newIdentity().then(() => { checkUrlPairHash(); });

    return {
        ready,
        getStateForTests: () => state,
        dispose() {
            state.disposed = true;
            listeners.abort();
            clearRendezvousTimer();
            if (state.reconnectTimer) win.clearTimeout(state.reconnectTimer);
            if (reaperInterval) win.clearInterval(reaperInterval);
            if (titleBlinkTimer) win.clearInterval(titleBlinkTimer);
            closeSocketOnly();
            revokeBlobUrls();
        }
    };
}

if (typeof window !== 'undefined' && !window.__GHOSTKEY_NO_AUTOSTART__ && typeof window.openpgp !== 'undefined') {
    startApp({
        document: window.document,
        window,
        openpgp: window.openpgp,
        fetch: window.fetch.bind(window),
        WebSocket: window.WebSocket,
        URL: window.URL,
        Blob: window.Blob,
        crypto: window.crypto
    });
} else if (typeof window !== 'undefined' && !window.__GHOSTKEY_NO_AUTOSTART__) {
    const hint = document.getElementById('relay-hint');
    if (hint) hint.textContent = 'openpgp.min.js could not be loaded, so this page cannot work. Reload it from your relay.';
}
