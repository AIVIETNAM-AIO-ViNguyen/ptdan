/**
 * UniTrade Reusable UI Components (including shared DataTable Component from Sprint Retro 2)
 */
window.UniTradeUI = (function () {
  const { escapeHtml, formatVnd, formatRelativeVn } = window.UniTradeApi;

  function showToast(message, type = 'info') {
    const stack = document.getElementById('toastStack');
    if (!stack) return;
    const el = document.createElement('div');
    el.className = 'toast ' + type;
    el.textContent = message;
    stack.appendChild(el);
    setTimeout(() => {
      el.style.opacity = '0';
      el.style.transition = 'opacity 0.25s';
      setTimeout(() => el.remove(), 260);
    }, 3600);
  }

  function showBanner(message) {
    const el = document.getElementById('globalBanner');
    if (!el) return;
    el.innerHTML = `
      <div class="container">
        <span>⚠️ ${escapeHtml(message)}</span>
        <button type="button" class="btn btn-sm btn-outline" id="dismissBannerBtn">Đóng</button>
      </div>
    `;
    el.classList.remove('hidden');
    document.getElementById('dismissBannerBtn').onclick = () => el.classList.add('hidden');
  }

  function hideBanner() {
    const el = document.getElementById('globalBanner');
    if (el) el.classList.add('hidden');
  }

  function openModal(title, bodyHtml, onMount) {
    const root = document.getElementById('modalRoot');
    document.getElementById('modalTitle').textContent = title;
    const body = document.getElementById('modalBody');
    body.innerHTML = bodyHtml;
    root.classList.remove('hidden');
    if (typeof onMount === 'function') {
      onMount(body);
    }
  }

  function closeModal() {
    const root = document.getElementById('modalRoot');
    if (root) root.classList.add('hidden');
  }

  function statusBadge(status) {
    switch (status) {
      case 'AVAILABLE':
        return '<span class="badge badge-available">Đang bán</span>';
      case 'SOLD':
        return '<span class="badge badge-sold">Đã bán</span>';
      case 'HIDDEN':
        return '<span class="badge badge-hidden">Đã ẩn</span>';
      case 'LOCKED':
        return '<span class="badge badge-locked">Bị khóa</span>';
      default:
        return '<span class="badge">' + escapeHtml(status) + '</span>';
    }
  }

  function reportStatusBadge(status) {
    switch (status) {
      case 'PENDING':
        return '<span class="badge badge-hidden">Chờ duyệt</span>';
      case 'RESOLVED_LOCKED':
        return '<span class="badge badge-locked">Đã khóa tin</span>';
      case 'DISMISSED':
        return '<span class="badge badge-sold">Đã bỏ qua</span>';
      default:
        return '<span class="badge">' + escapeHtml(status) + '</span>';
    }
  }

  function renderAvatar(name, avatarUrl, sizeClass = '') {
    const initial = (name || 'U').trim().charAt(0).toUpperCase();
    if (avatarUrl) {
      return `<span class="avatar ${sizeClass}"><img src="${escapeHtml(avatarUrl)}" alt="${escapeHtml(name)}" /></span>`;
    }
    return `<span class="avatar ${sizeClass}">${escapeHtml(initial)}</span>`;
  }

  function renderProductCard(item) {
    const isExchange = item.listingType === 'EXCHANGE';
    const priceText = formatVnd(item.price, item.listingType);
    const imgCountBadge = item.imageCount > 1
      ? `<span class="badge-img-count">📷 ${item.imageCount}</span>`
      : '';
    const statusPill = item.status !== 'AVAILABLE' ? statusBadge(item.status) : '';

    return `
      <article class="product-card" data-product-id="${item.id}" tabindex="0">
        <div class="product-thumb-wrap">
          <img src="${escapeHtml(item.thumbnailUrl)}" alt="${escapeHtml(item.title)}" loading="lazy" />
          <span class="badge badge-uni">${escapeHtml(item.university.code)}</span>
          ${imgCountBadge}
        </div>
        <div class="product-body">
          <h3 class="product-title">${escapeHtml(item.title)}</h3>
          <div class="product-price ${isExchange ? 'exchange' : ''}">${escapeHtml(priceText)}</div>
          <div class="product-tags">
            ${isExchange ? '<span class="badge badge-exchange">Trao đổi</span>' : ''}
            ${statusPill}
            <span class="tag-soft">${escapeHtml(item.conditionLabel)}</span>
            <span class="tag-soft">${escapeHtml(item.category.name)}</span>
          </div>
          <div class="product-footer">
            <span>${escapeHtml(item.sellerName)}</span>
            <span>${escapeHtml(formatRelativeVn(item.createdAt))}</span>
          </div>
        </div>
      </article>
    `;
  }

  /**
   * Reusable Data Table Component shared between User "Tin của tôi" and Admin Moderation Portal (Sprint Retro 2).
   */
  function renderDataTable(columns, rows, emptyText = 'Không có dữ liệu phù hợp.') {
    if (!rows || rows.length === 0) {
      return `
        <div class="empty-state">
          <p>${escapeHtml(emptyText)}</p>
        </div>
      `;
    }
    const headerHtml = columns.map(col => `<th>${escapeHtml(col.header)}</th>`).join('');
    const bodyHtml = rows.map(row => {
      const cells = columns.map(col => `<td>${col.render(row)}</td>`).join('');
      return `<tr>${cells}</tr>`;
    }).join('');

    return `
      <div class="table-wrap">
        <table class="data-table">
          <thead><tr>${headerHtml}</tr></thead>
          <tbody>${bodyHtml}</tbody>
        </table>
      </div>
    `;
  }

  return {
    showToast,
    showBanner,
    hideBanner,
    openModal,
    closeModal,
    statusBadge,
    reportStatusBadge,
    renderAvatar,
    renderProductCard,
    renderDataTable
  };
})();
