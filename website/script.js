/**
 * Fasal Drishti AI — Modern Landing Page Controller
 * Follows Modern Web Guidance for:
 * - Native <meta name="color-scheme"> dark/light toggle + cross-tab sync
 * - Native <dialog> top-layer exit animations + closedby="any" fallback
 * - Compositor-only IntersectionObserver scroll reveals
 * - QR Code generation & mobile drawer controls
 */

document.addEventListener('DOMContentLoaded', () => {
  const DOWNLOAD_URL = 'https://neo-files-transfer.pages.dev/download/mtre516vdmlr4152f2ab';

  // -------------------------------------------------------------------------
  // 1. Dark / Light Theme Toggle (Syncs <meta name="color-scheme"> + Storage)
  // -------------------------------------------------------------------------
  const colorSchemeMeta = document.querySelector('meta[name="color-scheme"]');
  const themeToggleBtn = document.getElementById('themeToggleBtn');

  function getActiveTheme() {
    const content = colorSchemeMeta?.getAttribute('content') || 'dark';
    if (content === 'light' || content === 'dark') return content;
    return window.matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark';
  }

  function applyTheme(theme) {
    if (colorSchemeMeta) {
      colorSchemeMeta.setAttribute('content', theme);
    }
    try {
      localStorage.setItem('color-scheme', theme);
      localStorage.setItem('theme', theme);
    } catch (e) {}
  }

  if (themeToggleBtn) {
    themeToggleBtn.addEventListener('click', () => {
      const next = getActiveTheme() === 'dark' ? 'light' : 'dark';
      applyTheme(next);
    });
  }

  window.addEventListener('storage', (e) => {
    if ((e.key === 'color-scheme' || e.key === 'theme') && (e.newValue === 'light' || e.newValue === 'dark')) {
      if (colorSchemeMeta) colorSchemeMeta.setAttribute('content', e.newValue);
    }
  });

  // -------------------------------------------------------------------------
  // 2. QR Code Generation
  // -------------------------------------------------------------------------
  function generateQRCodes() {
    if (typeof QRCode === 'undefined') return;
    const targets = [
      { id: 'heroQrCode', size: 146 },
      { id: 'modalQrCode', size: 170 }
    ];
    targets.forEach(({ id, size }) => {
      const el = document.getElementById(id);
      if (!el) return;
      el.innerHTML = '';
      new QRCode(el, {
        text: DOWNLOAD_URL,
        width: size,
        height: size,
        colorDark: '#064E3B',
        colorLight: '#FFFFFF',
        correctLevel: QRCode.CorrectLevel.H
      });
    });
  }

  if (typeof QRCode !== 'undefined') {
    generateQRCodes();
  } else {
    window.addEventListener('load', generateQRCodes);
  }

  // -------------------------------------------------------------------------
  // 3. Mobile Navigation Drawer
  // -------------------------------------------------------------------------
  const menuBtn = document.getElementById('menuBtn');
  const closeMenuBtn = document.getElementById('closeMenuBtn');
  const mobileDrawer = document.getElementById('mobileNavDrawer');
  const drawerBackdrop = document.getElementById('drawerBackdrop');

  function openDrawer() {
    mobileDrawer?.classList.add('open');
    drawerBackdrop?.classList.add('open');
    document.body.style.overflow = 'hidden';
  }

  function closeDrawer() {
    mobileDrawer?.classList.remove('open');
    drawerBackdrop?.classList.remove('open');
    document.body.style.overflow = '';
  }

  menuBtn?.addEventListener('click', openDrawer);
  closeMenuBtn?.addEventListener('click', closeDrawer);
  drawerBackdrop?.addEventListener('click', closeDrawer);
  document.querySelectorAll('.mobile-nav-link').forEach((el) => {
    el.addEventListener('click', closeDrawer);
  });

  // -------------------------------------------------------------------------
  // 4. Native <dialog> Modals + Top-Layer Exit Fallback + Light-Dismiss Fallback
  // -------------------------------------------------------------------------
  let supportsDisplayTransition;
  function canTransitionDisplay() {
    if (supportsDisplayTransition !== undefined) return supportsDisplayTransition;
    if (!window.CSS?.supports?.('transition-behavior', 'allow-discrete') || !document.body) {
      return false;
    }
    const probe = document.createElement('div');
    probe.style.cssText = 'transition: display 1s allow-discrete !important; display: block;';
    document.body.appendChild(probe);
    getComputedStyle(probe).display;
    probe.style.display = 'none';
    supportsDisplayTransition = getComputedStyle(probe).display === 'block';
    probe.remove();
    return supportsDisplayTransition;
  }

  function supportsTopLayerExit() {
    return Boolean(window.CSS?.supports?.('overlay', 'auto') && canTransitionDisplay());
  }

  async function closeTopLayer(dialog) {
    if (!dialog || !dialog.open) return;
    if (!supportsTopLayerExit()) {
      dialog.setAttribute('data-closing', '');
      const animations = dialog.getAnimations({ subtree: true });
      if (animations.length > 0) {
        await Promise.race([
          Promise.allSettled(animations.map((a) => a.finished)),
          new Promise((r) => setTimeout(r, 400))
        ]);
      }
      if (!dialog.hasAttribute('data-closing')) return;
      dialog.removeAttribute('data-closing');
    }
    dialog.close();
    if (!document.querySelector('dialog.fd-dialog[open]')) {
      document.documentElement.style.overflow = '';
      document.body.style.overflow = '';
    }
  }

  function openDialog(dialog) {
    if (!dialog) return;
    closeDrawer();
    dialog.removeAttribute('data-closing');
    if (!dialog.open) dialog.showModal();
    document.documentElement.style.overflow = 'hidden';
    document.body.style.overflow = 'hidden';
  }

  document.querySelectorAll('dialog.fd-dialog').forEach((dialog) => {
    dialog.addEventListener('close', () => {
      if (!document.querySelector('dialog.fd-dialog[open]')) {
        document.documentElement.style.overflow = '';
        document.body.style.overflow = '';
      }
    });
    dialog.addEventListener('cancel', (event) => {
      event.preventDefault();
      closeTopLayer(dialog);
    });

    // Fallback for browsers without <dialog closedby="any">
    if (!('closedBy' in HTMLDialogElement.prototype)) {
      dialog.addEventListener('click', (event) => {
        if (event.target !== dialog) return;
        const rect = dialog.getBoundingClientRect();
        const inside =
          rect.top <= event.clientY &&
          event.clientY <= rect.top + rect.height &&
          rect.left <= event.clientX &&
          event.clientX <= rect.left + rect.width;
        if (!inside) closeTopLayer(dialog);
      });
    }

    dialog.querySelectorAll('.dialog-close').forEach((btn) => {
      btn.addEventListener('click', () => closeTopLayer(dialog));
    });
  });

  const downloadModal = document.getElementById('downloadModal');
  const datasetModal = document.getElementById('datasetModal');
  const termsModal = document.getElementById('termsModal');
  const privacyModal = document.getElementById('privacyModal');

  document.querySelectorAll('.trigger-download-modal').forEach((btn) => {
    btn.addEventListener('click', () => openDialog(downloadModal));
  });
  document.querySelectorAll('.trigger-dataset-modal').forEach((btn) => {
    btn.addEventListener('click', () => openDialog(datasetModal));
  });
  document.getElementById('openTermsBtn')?.addEventListener('click', () => openDialog(termsModal));
  document.getElementById('openPrivacyBtn')?.addEventListener('click', () => openDialog(privacyModal));

  // -------------------------------------------------------------------------
  // 5. Copy APK Link + Toast Notification
  // -------------------------------------------------------------------------
  const toast = document.getElementById('toast');
  let toastTimer;
  function showToast(msg) {
    if (!toast) return;
    toast.textContent = msg;
    toast.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove('show'), 2400);
  }

  document.querySelectorAll('.btn-copy-link').forEach((btn) => {
    btn.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(DOWNLOAD_URL);
        showToast('APK download link copied!');
      } catch (e) {
        showToast('Copy failed — use Download button');
      }
    });
  });

  // -------------------------------------------------------------------------
  // 6. Scroll Reveal Observer (Compositor-Only, Reduced-Motion Safe)
  // -------------------------------------------------------------------------
  const reveals = document.querySelectorAll('.reveal');
  const prefersReduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  if (prefersReduced || !('IntersectionObserver' in window)) {
    reveals.forEach((el) => el.classList.add('is-visible'));
  } else {
    const observer = new IntersectionObserver(
      (entries) => {
        entries.forEach((entry) => {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible');
            observer.unobserve(entry.target);
          }
        });
      },
      { threshold: 0.1, rootMargin: '0px 0px -30px 0px' }
    );
    reveals.forEach((el) => observer.observe(el));
  }
});
