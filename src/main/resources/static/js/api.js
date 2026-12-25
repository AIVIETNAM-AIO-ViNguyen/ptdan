/**
 * UniTrade Frontend API Client, Auth Store, XSS Escaper & Client-Side Image Compressor (<1MB)
 */
window.UniTradeApi = (function () {
  const TOKEN_KEY = 'unitrade_jwt_token';
  const USER_KEY = 'unitrade_user_profile';

  function getToken() {
    return localStorage.getItem(TOKEN_KEY) || '';
  }

  function getUser() {
    try {
      const raw = localStorage.getItem(USER_KEY);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }

  function setSession(token, user) {
    if (token) localStorage.setItem(TOKEN_KEY, token);
    if (user) localStorage.setItem(USER_KEY, JSON.stringify(user));
  }

  function clearSession() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
  }

  async function request(url, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    const token = getToken();
    if (token) {
      headers['Authorization'] = 'Bearer ' + token;
    }
    if (options.body && !(options.body instanceof FormData) && !headers['Content-Type']) {
      headers['Content-Type'] = 'application/json';
    }

    const res = await fetch(url, Object.assign({}, options, { headers }));
    const contentType = res.headers.get('content-type') || '';
    let data = null;
    if (contentType.includes('application/json')) {
      data = await res.json();
    } else {
      data = { message: await res.text() };
    }

    if (!res.ok) {
      const err = new Error((data && data.message) || 'Yêu cầu thất bại (' + res.status + ')');
      err.status = res.status;
      err.fieldErrors = (data && data.fieldErrors) || {};
      err.data = data;
      throw err;
    }
    return data;
  }

  /**
   * US03 / Table 3.6 Risk #1:
   * Client-side HTML5 Canvas image compression ensuring uploaded files stay < 1MB.
   */
  async function compressImageUnder1MB(file) {
    const MAX_BYTES = 950 * 1024;
    if (!file || !file.type || !file.type.startsWith('image/')) {
      return { file, originalBytes: file ? file.size : 0, finalBytes: file ? file.size : 0, compressed: false };
    }
    if (file.size <= MAX_BYTES) {
      return { file, originalBytes: file.size, finalBytes: file.size, compressed: false };
    }

    const bitmapUrl = URL.createObjectURL(file);
    try {
      const img = await new Promise((resolve, reject) => {
        const el = new Image();
        el.onload = () => resolve(el);
        el.onerror = reject;
        el.src = bitmapUrl;
      });

      const maxDim = 1400;
      let width = img.naturalWidth || img.width;
      let height = img.naturalHeight || img.height;
      if (width > maxDim || height > maxDim) {
        const ratio = Math.min(maxDim / width, maxDim / height);
        width = Math.round(width * ratio);
        height = Math.round(height * ratio);
      }

      const canvas = document.createElement('canvas');
      canvas.width = width;
      canvas.height = height;
      const ctx = canvas.getContext('2d');
      ctx.drawImage(img, 0, 0, width, height);

      let quality = 0.82;
      let blob = await new Promise((res) => canvas.toBlob(res, 'image/jpeg', quality));
      while (blob && blob.size > MAX_BYTES && quality > 0.35) {
        quality -= 0.12;
        blob = await new Promise((res) => canvas.toBlob(res, 'image/jpeg', quality));
      }

      const baseName = (file.name || 'image').replace(/\.[^.]+$/, '');
      const compressedFile = new File([blob], baseName + '.jpg', { type: 'image/jpeg' });
      return {
        file: compressedFile,
        originalBytes: file.size,
        finalBytes: compressedFile.size,
        compressed: true
      };
    } finally {
      URL.revokeObjectURL(bitmapUrl);
    }
  }

  function escapeHtml(str) {
    if (str === null || str === undefined) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatVnd(amount, listingType) {
    if (listingType === 'EXCHANGE' && (!amount || Number(amount) === 0)) {
      return 'Trao đổi ngang';
    }
    return Number(amount || 0).toLocaleString('vi-VN') + ' ₫';
  }

  function formatDateVn(iso) {
    if (!iso) return '';
    try {
      return new Intl.DateTimeFormat('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit'
      }).format(new Date(iso));
    } catch {
      return iso;
    }
  }

  function formatRelativeVn(iso) {
    if (!iso) return '';
    const diffSec = Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 1000));
    if (diffSec < 60) return 'Vừa xong';
    if (diffSec < 3600) return Math.floor(diffSec / 60) + ' phút trước';
    if (diffSec < 86400) return Math.floor(diffSec / 3600) + ' giờ trước';
    const days = Math.floor(diffSec / 86400);
    if (days <= 30) return days + ' ngày trước';
    return formatDateVn(iso);
  }

  function formatBytes(bytes) {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(0) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(2) + ' MB';
  }

  return {
    getToken,
    getUser,
    setSession,
    clearSession,
    request,
    compressImageUnder1MB,
    escapeHtml,
    formatVnd,
    formatDateVn,
    formatRelativeVn,
    formatBytes
  };
})();
