/**
 * UniTrade Single Page Application (US01 - US12 / TC01 - TC15)
 */
(function () {
  const Api = window.UniTradeApi;
  const UI = window.UniTradeUI;
  const { escapeHtml, formatVnd, formatDateVn, formatRelativeVn, formatBytes } = Api;

  const state = {
    universities: [],
    categories: [],
    user: Api.getUser(),
    unreadNotifications: 0,
    filters: {
      q: '',
      universityCode: '',
      categorySlug: '',
      minPrice: '',
      maxPrice: '',
      condition: '',
      listingType: '',
      sort: 'newest',
      page: 0,
      size: 12
    },
    charts: []
  };

  /* ================= Initialization ================= */
  async function init() {
    bindGlobalEvents();
    try {
      const [unis, cats] = await Promise.all([
        Api.request('/api/universities'),
        Api.request('/api/categories')
      ]);
      state.universities = unis;
      state.categories = cats;
    } catch (e) {
      UI.showToast('Không thể tải dữ liệu danh mục hệ thống', 'error');
    }

    await refreshCurrentUser();
    renderNavbar();
    route();
  }

  async function refreshCurrentUser() {
    if (!Api.getToken()) {
      state.user = null;
      state.unreadNotifications = 0;
      return;
    }
    try {
      const me = await Api.request('/api/auth/me');
      state.user = me;
      Api.setSession(Api.getToken(), me);
      const notifRes = await Api.request('/api/profile/notifications');
      state.unreadNotifications = notifRes.unreadCount || 0;
    } catch {
      Api.clearSession();
      state.user = null;
      state.unreadNotifications = 0;
    }
  }

  function navigate(path) {
    if (window.location.pathname + window.location.search !== path) {
      window.history.pushState({}, '', path);
    }
    const suggestBox = document.getElementById('searchSuggestions');
    if (suggestBox) suggestBox.classList.add('hidden');
    closeMobileDrawer();
    UI.closeModal();
    route();
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function destroyCharts() {
    state.charts.forEach(ch => { try { ch.destroy(); } catch {} });
    state.charts = [];
  }

  /* ================= Global Events & Search Suggestions (US05) ================= */
  function bindGlobalEvents() {
    document.addEventListener('click', (e) => {
      const footerCat = e.target.closest('a[data-footer-cat]');
      if (footerCat) {
        e.preventDefault();
        state.filters.categorySlug = footerCat.getAttribute('data-footer-cat');
        state.filters.page = 0;
        navigate('/');
        return;
      }
      const link = e.target.closest('a[data-link]');
      if (link) {
        e.preventDefault();
        navigate(link.getAttribute('href'));
        return;
      }
      const card = e.target.closest('.product-card[data-product-id]');
      if (card) {
        navigate('/products/' + card.getAttribute('data-product-id'));
        return;
      }
      if (!e.target.closest('#navSearchWrap')) {
        document.getElementById('searchSuggestions').classList.add('hidden');
      }
    });

    window.addEventListener('popstate', () => route());

    document.getElementById('modalCloseBtn').addEventListener('click', UI.closeModal);
    document.getElementById('modalRoot').addEventListener('click', (e) => {
      if (e.target.id === 'modalRoot') UI.closeModal();
    });

    document.getElementById('closeDrawerBtn').addEventListener('click', closeMobileDrawer);
    document.getElementById('drawerBackdrop').addEventListener('click', closeMobileDrawer);

    // Global Search Form & Debounced Instant Suggestions
    const searchForm = document.getElementById('globalSearchForm');
    const searchInput = document.getElementById('globalSearchInput');
    const suggestBox = document.getElementById('searchSuggestions');

    searchForm.addEventListener('submit', (e) => {
      e.preventDefault();
      suggestBox.classList.add('hidden');
      state.filters.q = searchInput.value.trim();
      state.filters.page = 0;
      if (window.location.pathname !== '/') {
        navigate('/');
      } else {
        loadExploreResults();
      }
    });

    let debounceTimer = null;
    searchInput.addEventListener('input', () => {
      clearTimeout(debounceTimer);
      const q = searchInput.value.trim();
      if (q.length < 2) {
        suggestBox.classList.add('hidden');
        return;
      }
      debounceTimer = setTimeout(async () => {
        try {
          const items = await Api.request('/api/products/suggestions?q=' + encodeURIComponent(q));
          if (!items || items.length === 0) {
            suggestBox.classList.add('hidden');
            return;
          }
          suggestBox.innerHTML = items.map(it => `
            <div class="suggestion-item" data-suggest-id="${it.id}">
              <img src="${escapeHtml(it.thumbnailUrl)}" alt="" />
              <div class="suggestion-info">
                <div class="suggestion-title">${escapeHtml(it.title)}</div>
                <div class="suggestion-meta">
                  <span class="suggestion-price">${escapeHtml(formatVnd(it.price, it.listingType))}</span>
                  <span>• ${escapeHtml(it.universityCode)}</span>
                </div>
              </div>
            </div>
          `).join('');
          suggestBox.classList.remove('hidden');
          suggestBox.querySelectorAll('.suggestion-item').forEach(el => {
            el.addEventListener('click', () => {
              suggestBox.classList.add('hidden');
              navigate('/products/' + el.getAttribute('data-suggest-id'));
            });
          });
        } catch {
          suggestBox.classList.add('hidden');
        }
      }, 180);
    });
  }

  /* ================= Navbar ================= */
  function renderNavbar() {
    const nav = document.getElementById('navActions');
    if (!state.user) {
      nav.innerHTML = `
        <a href="/login" class="btn btn-ghost" data-link>Đăng nhập</a>
        <a href="/register" class="btn btn-primary" data-link>Đăng ký .edu.vn</a>
      `;
      return;
    }

    const isAdmin = state.user.role === 'ADMIN';
    const badge = state.unreadNotifications > 0
      ? `<span class="notif-badge">${state.unreadNotifications}</span>`
      : '';

    nav.innerHTML = `
      <a href="/post" class="btn btn-primary" data-link>+ Đăng tin</a>
      <a href="/my-listings" class="btn btn-outline hide-xs" data-link>Tin của tôi</a>
      ${isAdmin ? '<a href="/admin/dashboard" class="btn btn-emerald" data-link>Admin Portal</a>' : ''}
      <a href="/profile" class="btn btn-ghost notif-btn" data-link title="Hồ sơ & Thông báo">
        🔔${badge} <span class="hide-xs">${escapeHtml(state.user.fullName.split(' ').slice(-1)[0])}</span>
      </a>
      <button type="button" class="btn btn-ghost btn-sm" id="logoutBtn">Thoát</button>
    `;

    document.getElementById('logoutBtn').addEventListener('click', () => {
      Api.clearSession();
      state.user = null;
      state.unreadNotifications = 0;
      renderNavbar();
      UI.showToast('Đã đăng xuất khỏi hệ thống UniTrade', 'info');
      navigate('/');
    });
  }

  /* ================= Router ================= */
  function route() {
    destroyCharts();
    const path = window.location.pathname;

    if (path === '/' || path === '/index.html') {
      renderExplorePage();
    } else if (path === '/login') {
      renderLoginPage();
    } else if (path === '/register') {
      renderRegisterPage();
    } else if (path === '/post') {
      if (!requireAuth('/post')) return;
      const editId = new URLSearchParams(window.location.search).get('edit');
      renderPostListingPage(editId ? Number(editId) : null);
    } else if (path === '/my-listings') {
      if (!requireAuth('/my-listings')) return;
      renderMyListingsPage();
    } else if (path === '/profile') {
      if (!requireAuth('/profile')) return;
      renderProfilePage();
    } else if (path.startsWith('/products/')) {
      const id = Number(path.split('/')[2]);
      renderProductDetailPage(id);
    } else if (path.startsWith('/admin')) {
      renderAdminDashboardPage();
    } else {
      renderExplorePage();
    }
  }

  function requireAuth(returnTo) {
    if (!state.user) {
      UI.showToast('Vui lòng đăng nhập tài khoản sinh viên (.edu.vn) để tiếp tục', 'warning');
      navigate('/login?next=' + encodeURIComponent(returnTo));
      return false;
    }
    return true;
  }

  /* ================= Page 1: Explore / Search / Filter (US05, US06) ================= */
  const CATEGORY_LOCAL_THUMBS = {
    'giao-trinh-sach-cu': '/images/products/item-giai-tich-1.jpg',
    'thiet-bi-dien-tu': '/images/products/laptop-ultrabook.jpg',
    'do-gia-dung-phong-tro': '/images/products/noi-com-dien.jpg',
    'xe-dap-phuong-tien': '/images/products/xe-dap-sinh-vien.jpg',
    'dung-cu-hoc-tap': '/images/products/may-tinh-casio.jpg',
    'thoi-trang-sinh-vien': '/images/products/balo-laptop.jpg',
    'the-thao-giai-tri': '/images/products/item-dan-guitar.jpg',
    'do-trao-doi-khac': '/images/products/gia-do-laptop.jpg'
  };

  function renderExplorePage() {
    const app = document.getElementById('app');
    document.getElementById('globalSearchInput').value = state.filters.q;

    const catVisualCards = state.categories.map(c => {
      const thumb = CATEGORY_LOCAL_THUMBS[c.slug] || '/images/products/do-trao-doi-khac.jpg';
      const isActive = state.filters.categorySlug === c.slug;
      return `
        <button type="button" class="cat-visual-card ${isActive ? 'active' : ''}" data-cat="${escapeHtml(c.slug)}">
          <img src="${thumb}" alt="${escapeHtml(c.name)}" loading="lazy" />
          <span>${escapeHtml(c.name)}</span>
        </button>
      `;
    }).join('');

    app.innerHTML = `
      <div class="container">
        <section class="hero-card">
          <div>
            <span class="hero-eyebrow">🎓 Chợ đồ cũ tin cậy của sinh viên 12 Trường ĐH Hà Nội</span>
            <h1>Săn đồ cũ sinh viên — Giá hời, an tâm từng giao dịch</h1>
            <p>Mua bán giáo trình, laptop, đồ phòng trọ và trao đổi vật dụng học tập ngay tại khuôn viên trường. 100% thành viên xác thực email sinh viên <strong>.edu.vn</strong>.</p>
            <div class="hero-cta-row">
              <a href="/post" class="btn btn-hero-primary" data-link>+ Đăng tin thanh lý ngay</a>
              <button type="button" class="btn btn-hero-glass" id="heroExchangeBtn">🔄 Khám phá đồ trao đổi</button>
            </div>
            <div class="hero-trust-row">
              <span>✓ 500+ món đồ sẵn sàng</span>
              <span>✓ Giao dịch trực tiếp tại trường</span>
              <span>✓ Kết nối Zalo nhanh gọn</span>
            </div>
          </div>
          <div class="hero-media">
            <img src="/images/hero-campus.jpg" alt="Không gian trao đổi giáo trình và đồ học tập sinh viên UniTrade" />
            <span class="hero-media-caption">✓ Hình ảnh thực tế • Đã xác thực sinh viên</span>
          </div>
        </section>

        <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:12px;gap:10px;">
          <h2 style="margin:0;font-size:18px;font-weight:800;">Khám phá theo danh mục</h2>
          ${state.filters.categorySlug ? '<button type="button" class="btn btn-sm btn-ghost" id="clearCatBtn">Xem tất cả danh mục</button>' : ''}
        </div>
        <div class="category-visual-grid" id="categoryStrip">${catVisualCards}</div>

        <div class="explore-layout">
          <aside class="filter-sidebar" id="desktopFilterSidebar">
            ${buildFilterFormHtml('desktop')}
          </aside>

          <section>
            <div class="results-toolbar">
              <div class="results-meta">
                <strong id="resultCountLabel">Đang tải sản phẩm...</strong>
              </div>
              <div class="toolbar-right">
                <button type="button" class="btn btn-outline btn-sm mobile-filter-trigger" id="openMobileFilterBtn">
                  ⚙️ Bộ lọc
                </button>
                <select class="form-control" id="sortSelect" style="width:auto;min-width:170px;">
                  <option value="newest" ${state.filters.sort === 'newest' ? 'selected' : ''}>Mới đăng nhất</option>
                  <option value="price_asc" ${state.filters.sort === 'price_asc' ? 'selected' : ''}>Giá thấp đến cao</option>
                  <option value="price_desc" ${state.filters.sort === 'price_desc' ? 'selected' : ''}>Giá cao đến thấp</option>
                  <option value="popular" ${state.filters.sort === 'popular' ? 'selected' : ''}>Xem nhiều nhất</option>
                </select>
              </div>
            </div>

            <div id="activeFilterChips" class="quick-chips" style="margin-bottom:14px;"></div>
            <div id="productGridContainer"></div>
            <div id="paginationContainer" class="pagination"></div>
          </section>
        </div>
      </div>
    `;

    bindFilterEvents(document.getElementById('desktopFilterSidebar'), 'desktop');

    document.getElementById('categoryStrip').querySelectorAll('[data-cat]').forEach(btn => {
      btn.addEventListener('click', () => {
        const clicked = btn.getAttribute('data-cat');
        state.filters.categorySlug = (state.filters.categorySlug === clicked) ? '' : clicked;
        state.filters.page = 0;
        renderExplorePage();
      });
    });
    const clearCatBtn = document.getElementById('clearCatBtn');
    if (clearCatBtn) {
      clearCatBtn.addEventListener('click', () => {
        state.filters.categorySlug = '';
        state.filters.page = 0;
        renderExplorePage();
      });
    }

    document.getElementById('sortSelect').addEventListener('change', (e) => {
      state.filters.sort = e.target.value;
      state.filters.page = 0;
      loadExploreResults();
    });

    const heroExBtn = document.getElementById('heroExchangeBtn');
    if (heroExBtn) {
      heroExBtn.addEventListener('click', () => {
        state.filters.listingType = 'EXCHANGE';
        state.filters.categorySlug = '';
        state.filters.page = 0;
        renderExplorePage();
      });
    }

    document.getElementById('openMobileFilterBtn').addEventListener('click', openMobileDrawer);

    loadExploreResults();
  }

  function buildFilterFormHtml(prefix) {
    const uniOptions = [
      '<option value="">Tất cả 12 trường ĐH Hà Nội</option>',
      ...state.universities.map(u =>
        `<option value="${escapeHtml(u.code)}" ${state.filters.universityCode === u.code ? 'selected' : ''}>${escapeHtml(u.shortName)}</option>`
      )
    ].join('');

    const catOptions = [
      '<option value="">Tất cả danh mục</option>',
      ...state.categories.map(c =>
        `<option value="${escapeHtml(c.slug)}" ${state.filters.categorySlug === c.slug ? 'selected' : ''}>${escapeHtml(c.name)}</option>`
      )
    ].join('');

    return `
      <form class="filter-form" data-prefix="${prefix}">
        <div class="filter-section">
          <label class="filter-label">Trường Đại học</label>
          <select class="form-control" name="universityCode">${uniOptions}</select>
        </div>

        <div class="filter-section">
          <label class="filter-label">Danh mục sản phẩm</label>
          <select class="form-control" name="categorySlug">${catOptions}</select>
        </div>

        <div class="filter-section">
          <label class="filter-label">Khoảng giá (VNĐ)</label>
          <div class="price-inputs">
            <input type="number" class="form-control" name="minPrice" placeholder="Từ" min="0" step="10000" value="${escapeHtml(state.filters.minPrice)}" />
            <input type="number" class="form-control" name="maxPrice" placeholder="Đến" min="0" step="10000" value="${escapeHtml(state.filters.maxPrice)}" />
          </div>
          <div class="quick-chips">
            <button type="button" class="chip" data-price="0-50000">&lt; 50k</button>
            <button type="button" class="chip" data-price="50000-200000">50k – 200k</button>
            <button type="button" class="chip" data-price="200000-500000">200k – 500k</button>
            <button type="button" class="chip" data-price="500000-">&gt; 500k</button>
          </div>
        </div>

        <div class="filter-section">
          <label class="filter-label">Tình trạng đồ cũ</label>
          <select class="form-control" name="condition">
            <option value="">Tất cả tình trạng</option>
            <option value="NEW_100" ${state.filters.condition === 'NEW_100' ? 'selected' : ''}>Mới 100%</option>
            <option value="LIKE_NEW_90" ${state.filters.condition === 'LIKE_NEW_90' ? 'selected' : ''}>Như mới (90-99%)</option>
            <option value="USED_70" ${state.filters.condition === 'USED_70' ? 'selected' : ''}>Đã sử dụng (70-89%)</option>
            <option value="OLD" ${state.filters.condition === 'OLD' ? 'selected' : ''}>Cũ (&lt;70%)</option>
          </select>
        </div>

        <div class="filter-section">
          <label class="filter-label">Hình thức giao dịch</label>
          <select class="form-control" name="listingType">
            <option value="">Tất cả (Bán &amp; Trao đổi)</option>
            <option value="SELL" ${state.filters.listingType === 'SELL' ? 'selected' : ''}>Thanh lý (Có giá)</option>
            <option value="EXCHANGE" ${state.filters.listingType === 'EXCHANGE' ? 'selected' : ''}>Trao đổi đồ</option>
          </select>
        </div>

        <div style="display:flex;gap:8px;margin-top:12px;">
          <button type="submit" class="btn btn-primary btn-block">Áp dụng lọc</button>
          <button type="button" class="btn btn-outline" data-reset-filters>Xóa</button>
        </div>
      </form>
    `;
  }

  function bindFilterEvents(container, prefix) {
    if (!container) return;
    const form = container.querySelector('.filter-form');
    if (!form) return;

    form.querySelectorAll('[data-price]').forEach(btn => {
      btn.addEventListener('click', () => {
        const [min, max] = btn.getAttribute('data-price').split('-');
        form.elements.minPrice.value = min || '';
        form.elements.maxPrice.value = max || '';
      });
    });

    form.addEventListener('submit', (e) => {
      e.preventDefault();
      state.filters.universityCode = form.elements.universityCode.value;
      state.filters.categorySlug = form.elements.categorySlug.value;
      state.filters.minPrice = form.elements.minPrice.value;
      state.filters.maxPrice = form.elements.maxPrice.value;
      state.filters.condition = form.elements.condition.value;
      state.filters.listingType = form.elements.listingType.value;
      state.filters.page = 0;
      if (prefix === 'mobile') closeMobileDrawer();
      renderExplorePage();
    });

    const resetBtn = form.querySelector('[data-reset-filters]');
    if (resetBtn) {
      resetBtn.addEventListener('click', () => {
        state.filters = {
          q: '', universityCode: '', categorySlug: '',
          minPrice: '', maxPrice: '', condition: '', listingType: '',
          sort: 'newest', page: 0, size: 12
        };
        document.getElementById('globalSearchInput').value = '';
        if (prefix === 'mobile') closeMobileDrawer();
        renderExplorePage();
      });
    }
  }

  function openMobileDrawer() {
    const body = document.getElementById('mobileDrawerBody');
    body.innerHTML = buildFilterFormHtml('mobile');
    bindFilterEvents(body, 'mobile');
    document.getElementById('drawerBackdrop').classList.remove('hidden');
    document.getElementById('mobileFilterDrawer').classList.remove('hidden');
  }

  function closeMobileDrawer() {
    document.getElementById('drawerBackdrop').classList.add('hidden');
    document.getElementById('mobileFilterDrawer').classList.add('hidden');
  }

  async function loadExploreResults() {
    const grid = document.getElementById('productGridContainer');
    const pag = document.getElementById('paginationContainer');
    const countLabel = document.getElementById('resultCountLabel');
    const chipsBox = document.getElementById('activeFilterChips');
    if (!grid) return;

    // Render active filter chips
    const activeChips = [];
    if (state.filters.q) activeChips.push(`Từ khóa: "${state.filters.q}"`);
    if (state.filters.universityCode) activeChips.push(`Trường: ${state.filters.universityCode}`);
    if (state.filters.minPrice || state.filters.maxPrice) {
      activeChips.push(`Giá: ${state.filters.minPrice ? Number(state.filters.minPrice).toLocaleString('vi-VN') : '0'}đ – ${state.filters.maxPrice ? Number(state.filters.maxPrice).toLocaleString('vi-VN') + 'đ' : '∞'}`);
    }
    if (state.filters.condition) activeChips.push(`Tình trạng: ${state.filters.condition}`);
    if (state.filters.listingType) activeChips.push(`Hình thức: ${state.filters.listingType === 'EXCHANGE' ? 'Trao đổi' : 'Bán'}`);
    chipsBox.innerHTML = activeChips.map(c => `<span class="chip active">${escapeHtml(c)}</span>`).join('');

    const params = new URLSearchParams();
    if (state.filters.q) params.set('q', state.filters.q);
    if (state.filters.universityCode) params.set('universityCode', state.filters.universityCode);
    if (state.filters.categorySlug) params.set('categorySlug', state.filters.categorySlug);
    if (state.filters.minPrice) params.set('minPrice', state.filters.minPrice);
    if (state.filters.maxPrice) params.set('maxPrice', state.filters.maxPrice);
    if (state.filters.condition) params.set('condition', state.filters.condition);
    if (state.filters.listingType) params.set('listingType', state.filters.listingType);
    params.set('sort', state.filters.sort);
    params.set('page', String(state.filters.page));
    params.set('size', String(state.filters.size));

    grid.innerHTML = '<div class="card" style="text-align:center;color:var(--text-muted);">Đang tìm kiếm sản phẩm...</div>';

    try {
      const res = await Api.request('/api/products/search?' + params.toString());
      countLabel.textContent = `Hiển thị ${res.totalElements.toLocaleString('vi-VN')} sản phẩm phù hợp`;

      if (!res.items || res.items.length === 0) {
        // TC07: Empty state message + keyword suggestions
        const suggs = (res.suggestedKeywords || []).map(kw =>
          `<button type="button" class="chip" data-try-kw="${escapeHtml(kw)}">${escapeHtml(kw)}</button>`
        ).join('');
        grid.innerHTML = `
          <div class="empty-state">
            <div style="font-size:38px;">🔎</div>
            <h3>${escapeHtml(res.emptyMessage || 'Không tìm thấy sản phẩm phù hợp')}</h3>
            <p>Hãy thử nới lỏng khoảng giá, đổi trường đại học hoặc chọn các từ khóa phổ biến dưới đây:</p>
            <div class="quick-chips" style="justify-content:center;margin-bottom:16px;">${suggs}</div>
            <button type="button" class="btn btn-outline" id="clearEmptyFiltersBtn">Hiển thị tất cả sản phẩm</button>
          </div>
        `;
        grid.querySelectorAll('[data-try-kw]').forEach(btn => {
          btn.addEventListener('click', () => {
            state.filters.q = btn.getAttribute('data-try-kw');
            state.filters.page = 0;
            document.getElementById('globalSearchInput').value = state.filters.q;
            loadExploreResults();
          });
        });
        document.getElementById('clearEmptyFiltersBtn').addEventListener('click', () => {
          state.filters = { q: '', universityCode: '', categorySlug: '', minPrice: '', maxPrice: '', condition: '', listingType: '', sort: 'newest', page: 0, size: 12 };
          document.getElementById('globalSearchInput').value = '';
          renderExplorePage();
        });
        pag.innerHTML = '';
        return;
      }

      grid.innerHTML = `<div class="product-grid">${res.items.map(UI.renderProductCard).join('')}</div>`;
      renderPagination(pag, res.page, res.totalPages);
    } catch (e) {
      grid.innerHTML = `<div class="empty-state"><h3>Lỗi tải dữ liệu</h3><p>${escapeHtml(e.message)}</p></div>`;
    }
  }

  function renderPagination(container, current, totalPages) {
    if (totalPages <= 1) {
      container.innerHTML = '';
      return;
    }
    const buttons = [];
    buttons.push(`<button class="page-btn" ${current === 0 ? 'disabled' : ''} data-page="${current - 1}">← Trước</button>`);
    const start = Math.max(0, current - 2);
    const end = Math.min(totalPages - 1, current + 2);
    for (let i = start; i <= end; i++) {
      buttons.push(`<button class="page-btn ${i === current ? 'active' : ''}" data-page="${i}">${i + 1}</button>`);
    }
    buttons.push(`<button class="page-btn" ${current >= totalPages - 1 ? 'disabled' : ''} data-page="${current + 1}">Sau →</button>`);
    container.innerHTML = buttons.join('');
    container.querySelectorAll('[data-page]').forEach(btn => {
      btn.addEventListener('click', () => {
        state.filters.page = Number(btn.getAttribute('data-page'));
        loadExploreResults();
        window.scrollTo({ top: 180, behavior: 'smooth' });
      });
    });
  }

  /* ================= Page 2: Product Detail + Image Slider + Contact Zalo + Report (US07, US08, US10) ================= */
  async function renderProductDetailPage(productId) {
    const app = document.getElementById('app');
    app.innerHTML = '<div class="container"><div class="card">Đang tải thông tin sản phẩm...</div></div>';

    try {
      const p = await Api.request('/api/products/' + productId);
      const images = p.images && p.images.length ? p.images : [{ imageUrl: '/images/placeholder-item.svg' }];
      const isOwner = state.user && state.user.id === p.seller.id;

      app.innerHTML = `
        <div class="container">
          <nav class="breadcrumb">
            <a href="/" data-link>Trang chủ</a> <span>/</span>
            <span>${escapeHtml(p.category.name)}</span> <span>/</span>
            <strong>${escapeHtml(p.code)}</strong>
          </nav>

          <div class="detail-grid">
            <!-- Left: Multi-Image Slider & Description -->
            <div class="card">
              <div class="slider-main">
                <img id="sliderMainImg" src="${escapeHtml(images[0].imageUrl)}" alt="${escapeHtml(p.title)}" />
                ${images.length > 1 ? `
                  <button type="button" class="slider-arrow slider-prev" id="sliderPrev" aria-label="Ảnh trước">‹</button>
                  <button type="button" class="slider-arrow slider-next" id="sliderNext" aria-label="Ảnh tiếp">›</button>
                ` : ''}
              </div>
              ${images.length > 1 ? `
                <div class="slider-thumbs" id="sliderThumbs">
                  ${images.map((img, idx) => `
                    <button type="button" class="slider-thumb ${idx === 0 ? 'active' : ''}" data-idx="${idx}">
                      <img src="${escapeHtml(img.imageUrl)}" alt="Ảnh ${idx + 1}" loading="lazy" />
                    </button>
                  `).join('')}
                </div>
              ` : ''}

              <div class="description-box">
                <h3 style="margin:0 0 8px;color:var(--text);">Mô tả chi tiết sản phẩm</h3>
                <div>${escapeHtml(p.description)}</div>
              </div>
            </div>

            <!-- Right: Price, Specs, Seller Info & Contact CTA -->
            <div class="card">
              <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;">
                <span class="tag-soft">Mã tin: <strong>${escapeHtml(p.code)}</strong></span>
                ${UI.statusBadge(p.status)}
              </div>

              <h1 style="margin:12px 0 4px;font-size:22px;line-height:1.3;">${escapeHtml(p.title)}</h1>
              <div class="detail-price">${escapeHtml(formatVnd(p.price, p.listingType))}</div>

              ${p.status === 'LOCKED' && p.lockReason ? `
                <div style="background:var(--danger-soft);border:1px solid #fecaca;color:#991b1b;padding:10px 12px;border-radius:8px;margin-bottom:14px;font-size:13px;">
                  <strong>Bài đăng bị khóa:</strong> ${escapeHtml(p.lockReason)}
                </div>
              ` : ''}

              <div class="detail-specs">
                <div class="spec-item"><span>Trường đại học</span><strong>${escapeHtml(p.university.shortName)}</strong></div>
                <div class="spec-item"><span>Tình trạng</span><strong>${escapeHtml(p.conditionLabel)}</strong></div>
                <div class="spec-item"><span>Danh mục</span><strong>${escapeHtml(p.category.name)}</strong></div>
                <div class="spec-item"><span>Hình thức</span><strong>${p.listingType === 'EXCHANGE' ? 'Trao đổi đồ' : 'Thanh lý bán'}</strong></div>
                <div class="spec-item"><span>Ngày đăng</span><strong>${escapeHtml(formatDateVn(p.createdAt))}</strong></div>
                <div class="spec-item"><span>Lượt xem</span><strong>${p.viewCount} lượt</strong></div>
              </div>

              <div class="seller-box">
                ${UI.renderAvatar(p.seller.fullName, p.seller.avatarUrl)}
                <div style="flex:1;min-width:0;">
                  <div style="font-weight:700;font-size:15px;">${escapeHtml(p.seller.fullName)}</div>
                  <div style="font-size:12.5px;color:var(--text-muted);">🎓 ${escapeHtml(p.seller.universityShortName)}</div>
                  <div style="font-size:12px;color:var(--emerald);font-weight:600;">✓ Đã xác thực .edu.vn • ${p.seller.activeListingCount} tin đang bán</div>
                </div>
              </div>

              <div class="detail-actions">
                ${p.status === 'SOLD' ? `
                  <button type="button" class="btn btn-outline btn-lg btn-block" disabled>Sản phẩm này đã được bán</button>
                ` : `
                  <button type="button" class="btn btn-primary btn-lg btn-block" id="contactSellerBtn">
                    📞 Liên hệ người bán (Xem SĐT / Zalo)
                  </button>
                `}
                ${isOwner ? `
                  <a href="/my-listings" class="btn btn-outline btn-block" data-link>Quản lý tin đăng này</a>
                ` : `
                  <button type="button" class="btn btn-outline btn-block" id="reportListingBtn">
                    🚩 Báo cáo tin vi phạm / lừa đảo
                  </button>
                `}
              </div>

              <p style="margin:14px 0 0;font-size:12px;color:var(--text-muted);">
                💡 Mẹo an toàn UniTrade: Luôn kiểm tra đồ trực tiếp tại khuôn viên trường/KTX, không chuyển khoản đặt cọc trước cho người lạ.
              </p>
            </div>
          </div>

          ${p.relatedProducts && p.relatedProducts.length ? `
            <section style="margin-top:34px;">
              <h2 style="font-size:20px;margin:0 0 16px;">Sản phẩm tương tự cùng danh mục</h2>
              <div class="product-grid">${p.relatedProducts.map(UI.renderProductCard).join('')}</div>
            </section>
          ` : ''}
        </div>
      `;

      // Slider Logic
      let currentSlide = 0;
      const mainImg = document.getElementById('sliderMainImg');
      const thumbs = document.querySelectorAll('.slider-thumb');

      function showSlide(idx) {
        currentSlide = (idx + images.length) % images.length;
        mainImg.src = images[currentSlide].imageUrl;
        thumbs.forEach((t, i) => t.classList.toggle('active', i === currentSlide));
      }

      const prevBtn = document.getElementById('sliderPrev');
      const nextBtn = document.getElementById('sliderNext');
      if (prevBtn) prevBtn.addEventListener('click', () => showSlide(currentSlide - 1));
      if (nextBtn) nextBtn.addEventListener('click', () => showSlide(currentSlide + 1));
      thumbs.forEach(t => t.addEventListener('click', () => showSlide(Number(t.getAttribute('data-idx')))));

      mainImg.addEventListener('click', () => {
        UI.openModal('Xem ảnh phóng to', `<img src="${escapeHtml(images[currentSlide].imageUrl)}" style="width:100%;border-radius:10px;" />`);
      });

      // US08 / TC10: Reveal Seller Phone & Zalo Modal with Rate Limiting
      const contactBtn = document.getElementById('contactSellerBtn');
      if (contactBtn) {
        contactBtn.addEventListener('click', async () => {
          if (!state.user) {
            UI.showToast('Vui lòng đăng nhập tài khoản .edu.vn để xem số điện thoại & Zalo người bán', 'warning');
            navigate('/login?next=' + encodeURIComponent('/products/' + p.id));
            return;
          }
          contactBtn.disabled = true;
          try {
            const c = await Api.request(`/api/products/${p.id}/contact`, { method: 'POST' });
            UI.openModal('Thông tin liên hệ người bán', `
              <div class="contact-phone-box">
                <div style="font-size:13px;color:var(--text-secondary);">Người bán: <strong>${escapeHtml(c.sellerName)}</strong></div>
                <div class="contact-phone-number">${escapeHtml(c.phone)}</div>
                <div style="font-size:12px;color:var(--text-muted);">Hạn mức chống spam còn lại trong phút: ${c.remainingQuotaThisMinute}/${c.maxQuotaPerMinute} lượt</div>
              </div>
              <div style="display:flex;flex-direction:column;gap:10px;">
                <a href="${escapeHtml(c.zaloUrl)}" target="_blank" rel="noopener" class="btn btn-primary btn-lg btn-block">
                  💬 Mở Zalo liên hệ ngay (${escapeHtml(c.phone)})
                </a>
                <div style="display:flex;gap:8px;">
                  <a href="tel:${escapeHtml(c.phone)}" class="btn btn-emerald btn-block">📞 Gọi điện thoại</a>
                  <button type="button" class="btn btn-outline btn-block" id="copyPhoneBtn">📋 Sao chép SĐT</button>
                </div>
              </div>
            `, () => {
              document.getElementById('copyPhoneBtn').addEventListener('click', () => {
                navigator.clipboard.writeText(c.phone).then(() => UI.showToast('Đã sao chép số điện thoại ' + c.phone, 'success'));
              });
            });
          } catch (err) {
            UI.showToast(err.message, 'error');
          } finally {
            contactBtn.disabled = false;
          }
        });
      }

      // US10 / TC12: Report Listing Modal
      const reportBtn = document.getElementById('reportListingBtn');
      if (reportBtn) {
        reportBtn.addEventListener('click', () => {
          if (!state.user) {
            UI.showToast('Vui lòng đăng nhập để gửi báo cáo vi phạm', 'warning');
            navigate('/login?next=' + encodeURIComponent('/products/' + p.id));
            return;
          }
          openReportModal(p);
        });
      }
    } catch (err) {
      app.innerHTML = `
        <div class="container">
          <div class="empty-state">
            <h3>Không thể hiển thị bài đăng</h3>
            <p>${escapeHtml(err.message)}</p>
            <a href="/" class="btn btn-primary" data-link>Quay lại trang chủ</a>
          </div>
        </div>
      `;
    }
  }

  function openReportModal(product) {
    UI.openModal('Báo cáo tin đăng vi phạm', `
      <form id="reportForm">
        <p style="margin:0 0 14px;font-size:13.5px;color:var(--text-secondary);">
          Đang báo cáo tin <strong>${escapeHtml(product.code)}</strong> — ${escapeHtml(product.title)}
        </p>
        <div class="form-group">
          <label>Lý do báo cáo vi phạm *</label>
          <select class="form-control" name="reason" required>
            <option value="SCAM">Lừa đảo (yêu cầu chuyển khoản trước, cọc ảo...)</option>
            <option value="FAKE_ITEM">Hàng giả / Không đúng mô tả thực tế</option>
            <option value="WRONG_PRICE_CATEGORY">Sai danh mục / Đăng giá ảo</option>
            <option value="SPAM_OFFENSIVE">Spam / Nội dung phản cảm</option>
            <option value="OTHER">Lý do khác</option>
          </select>
        </div>
        <div class="form-group">
          <label>Mô tả chi tiết dấu hiệu vi phạm (tối thiểu 10 ký tự) *</label>
          <textarea class="form-control" name="description" rows="4" minlength="10" required placeholder="Ví dụ: Yêu cầu chuyển khoản trước 100k, không cho xem hàng trực tiếp tại trường..."></textarea>
          <div class="field-error hidden" id="reportErrorBox"></div>
        </div>
        <button type="submit" class="btn btn-danger btn-block">Gửi báo cáo vi phạm</button>
      </form>
    `, (body) => {
      const form = body.querySelector('#reportForm');
      const errBox = body.querySelector('#reportErrorBox');
      form.addEventListener('submit', async (e) => {
        e.preventDefault();
        errBox.classList.add('hidden');
        const submitBtn = form.querySelector('button[type="submit"]');
        submitBtn.disabled = true;
        try {
          const res = await Api.request('/api/reports', {
            method: 'POST',
            body: JSON.stringify({
              productId: product.id,
              reason: form.elements.reason.value,
              description: form.elements.description.value.trim()
            })
          });
          UI.closeModal();
          UI.showToast(res.message || 'Cảm ơn bạn đã gửi báo cáo vi phạm!', 'success');
        } catch (err) {
          errBox.textContent = err.message;
          errBox.classList.remove('hidden');
        } finally {
          submitBtn.disabled = false;
        }
      });
    });
  }

  /* ================= Page 3: Login & Register (US01, US02 / TC01, TC02, TC03) ================= */
  function renderLoginPage() {
    const app = document.getElementById('app');
    const nextUrl = new URLSearchParams(window.location.search).get('next') || '/';
    app.innerHTML = `
      <div class="container">
        <div class="auth-wrap card">
          <h1 style="margin:0 0 6px;font-size:24px;">Đăng nhập UniTrade</h1>
          <p style="margin:0 0 20px;color:var(--text-muted);font-size:14px;">Đăng nhập bằng tài khoản sinh viên (.edu.vn) để đăng tin và liên hệ người bán.</p>

          <form id="loginForm">
            <div class="form-group">
              <label>Email sinh viên (.edu.vn)</label>
              <input type="email" class="form-control" name="email" required placeholder="sinhvien@haui.edu.vn" />
            </div>
            <div class="form-group">
              <label>Mật khẩu</label>
              <input type="password" class="form-control" name="password" required placeholder="Nhập mật khẩu..." />
            </div>
            <div class="field-error hidden" id="loginError" style="margin-bottom:12px;"></div>
            <button type="submit" class="btn btn-primary btn-lg btn-block">Đăng nhập</button>
          </form>

          <div class="demo-box">
            <strong>Tài khoản Demo kiểm thử nhanh (1-click):</strong>
            <div class="demo-box-btns">
              <button type="button" class="btn btn-sm btn-outline" id="fillStudentDemo">🎓 Sinh viên (HaUI)</button>
              <button type="button" class="btn btn-sm btn-emerald" id="fillAdminDemo">🛡️ Quản trị viên (Admin)</button>
            </div>
          </div>

          <p style="margin:18px 0 0;text-align:center;font-size:13.5px;color:var(--text-muted);">
            Chưa có tài khoản? <a href="/register" style="color:var(--primary);font-weight:700;" data-link>Đăng ký bằng email .edu.vn</a>
          </p>
        </div>
      </div>
    `;

    const form = document.getElementById('loginForm');
    const errEl = document.getElementById('loginError');

    document.getElementById('fillStudentDemo').addEventListener('click', () => {
      form.elements.email.value = 'sinhvien@haui.edu.vn';
      form.elements.password.value = 'Pass123@';
    });
    document.getElementById('fillAdminDemo').addEventListener('click', () => {
      form.elements.email.value = 'admin@unitrade.edu.vn';
      form.elements.password.value = 'Admin123@';
    });

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      errEl.classList.add('hidden');
      try {
        const res = await Api.request('/api/auth/login', {
          method: 'POST',
          body: JSON.stringify({
            email: form.elements.email.value.trim(),
            password: form.elements.password.value
          })
        });
        Api.setSession(res.token, res.user);
        state.user = res.user;
        await refreshCurrentUser();
        renderNavbar();
        UI.hideBanner();
        UI.showToast('Chào mừng ' + res.user.fullName + ' quay trở lại!', 'success');
        navigate(nextUrl);
      } catch (err) {
        errEl.textContent = err.message;
        errEl.classList.remove('hidden');
      }
    });
  }

  function renderRegisterPage() {
    const app = document.getElementById('app');
    const uniOpts = state.universities.map(u =>
      `<option value="${u.id}">${escapeHtml(u.name)} (${escapeHtml(u.code)})</option>`
    ).join('');

    app.innerHTML = `
      <div class="container">
        <div class="auth-wrap card">
          <h1 style="margin:0 0 6px;font-size:24px;">Đăng ký tài khoản sinh viên</h1>
          <p style="margin:0 0 20px;color:var(--text-muted);font-size:14px;">Chỉ chấp nhận email giáo dục đuôi <code>.edu.vn</code> để xây dựng cộng đồng giao dịch an toàn.</p>

          <form id="registerForm" novalidate>
            <div class="form-group">
              <label>Họ và tên *</label>
              <input type="text" class="form-control" name="fullName" required placeholder="Nguyễn Văn A" />
            </div>
            <div class="form-group">
              <label>Email sinh viên (.edu.vn) *</label>
              <input type="email" class="form-control" name="email" id="regEmailInput" required placeholder="nguyenvana@sv.edu.vn" />
              <div class="field-error hidden" id="regEmailError"></div>
            </div>
            <div class="form-group">
              <label>Trường Đại học *</label>
              <select class="form-control" name="universityId" required>${uniOpts}</select>
            </div>
            <div class="form-row-2">
              <div class="form-group">
                <label>Số điện thoại (Zalo)</label>
                <input type="tel" class="form-control" name="phone" placeholder="09xxxxxxxx" />
              </div>
              <div class="form-group">
                <label>Mật khẩu *</label>
                <input type="password" class="form-control" name="password" required minlength="6" placeholder="Tối thiểu 6 ký tự" />
              </div>
            </div>
            <div class="field-error hidden" id="regGeneralError" style="margin-bottom:12px;"></div>
            <button type="submit" class="btn btn-primary btn-lg btn-block">Đăng ký &amp; Kích hoạt tài khoản</button>
          </form>

          <p style="margin:18px 0 0;text-align:center;font-size:13.5px;color:var(--text-muted);">
            Đã có tài khoản? <a href="/login" style="color:var(--primary);font-weight:700;" data-link>Đăng nhập ngay</a>
          </p>
        </div>
      </div>
    `;

    const form = document.getElementById('registerForm');
    const emailInput = document.getElementById('regEmailInput');
    const emailErr = document.getElementById('regEmailError');
    const genErr = document.getElementById('regGeneralError');

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      emailInput.classList.remove('is-invalid');
      emailErr.classList.add('hidden');
      genErr.classList.add('hidden');

      const email = emailInput.value.trim();
      // Client-side pre-check matching TC02 exact feedback
      if (!/^[a-zA-Z0-9._%+-]+@([a-zA-Z0-9-]+\.)+edu\.vn$/i.test(email)) {
        emailInput.classList.add('is-invalid');
        emailErr.textContent = 'Email phải thuộc đuôi giáo dục (.edu.vn)';
        emailErr.classList.remove('hidden');
        return;
      }

      try {
        const res = await Api.request('/api/auth/register', {
          method: 'POST',
          body: JSON.stringify({
            fullName: form.elements.fullName.value.trim(),
            email,
            password: form.elements.password.value,
            phone: form.elements.phone.value.trim(),
            universityId: Number(form.elements.universityId.value)
          })
        });
        Api.setSession(res.token, res.user);
        state.user = res.user;
        renderNavbar();
        UI.showToast(res.message, 'success');
        navigate('/');
      } catch (err) {
        if (err.fieldErrors && err.fieldErrors.email) {
          emailInput.classList.add('is-invalid');
          emailErr.textContent = err.fieldErrors.email;
          emailErr.classList.remove('hidden');
        } else {
          genErr.textContent = err.message;
          genErr.classList.remove('hidden');
        }
      }
    });
  }

  /* ================= Page 4: Post / Edit Listing + Multi-Image Compression (US03 / TC04, TC05) ================= */
  async function renderPostListingPage(editProductId) {
    const app = document.getElementById('app');
    let existing = null;
    if (editProductId) {
      try {
        existing = await Api.request('/api/products/' + editProductId);
      } catch (err) {
        UI.showToast(err.message, 'error');
        navigate('/my-listings');
        return;
      }
    }

    const uploadedUrls = existing ? existing.images.map(i => i.imageUrl) : [];
    const defaultUniId = existing ? existing.university.id : (state.user.university ? state.user.university.id : '');

    app.innerHTML = `
      <div class="container" style="max-width:820px;">
        <div class="card">
          <h1 style="margin:0 0 6px;font-size:24px;">${existing ? 'Chỉnh sửa tin đăng ' + escapeHtml(existing.code) : 'Đăng tin thanh lý &amp; trao đổi đồ cũ'}</h1>
          <p style="margin:0 0 22px;color:var(--text-muted);font-size:14px;">Ảnh chụp từ điện thoại sẽ tự động được nén trình duyệt xuống &lt;1MB để tải lên siêu nhanh.</p>

          <form id="postListingForm" novalidate>
            <div class="form-group">
              <label>Tiêu đề sản phẩm *</label>
              <input type="text" class="form-control" name="title" required value="${existing ? escapeHtml(existing.title) : ''}" placeholder="Ví dụ: Sách Giải tích 1 kèm đề cương ôn thi" />
            </div>

            <div class="form-row-2">
              <div class="form-group">
                <label>Danh mục sản phẩm *</label>
                <select class="form-control" name="categoryId" required>
                  ${state.categories.map(c => `<option value="${c.id}" ${existing && existing.category.id === c.id ? 'selected' : ''}>${escapeHtml(c.name)}</option>`).join('')}
                </select>
              </div>
              <div class="form-group">
                <label>Trường Đại học / Khu vực giao dịch *</label>
                <select class="form-control" name="universityId" required>
                  ${state.universities.map(u => `<option value="${u.id}" ${Number(defaultUniId) === u.id ? 'selected' : ''}>${escapeHtml(u.shortName)}</option>`).join('')}
                </select>
              </div>
            </div>

            <div class="form-row-2">
              <div class="form-group">
                <label>Hình thức giao dịch *</label>
                <select class="form-control" name="listingType" id="postListingType">
                  <option value="SELL" ${!existing || existing.listingType === 'SELL' ? 'selected' : ''}>Thanh lý bán (Nhập giá)</option>
                  <option value="EXCHANGE" ${existing && existing.listingType === 'EXCHANGE' ? 'selected' : ''}>Trao đổi đồ tương đương (0đ)</option>
                </select>
              </div>
              <div class="form-group">
                <label>Giá bán mong muốn (VNĐ) *</label>
                <input type="number" class="form-control" name="price" id="postPriceInput" min="0" step="5000" value="${existing && existing.price > 0 ? existing.price : ''}" placeholder="Ví dụ: 50000" />
                <div class="field-error hidden" id="postPriceError"></div>
              </div>
            </div>

            <div class="form-group">
              <label>Tình trạng sử dụng *</label>
              <select class="form-control" name="condition">
                <option value="NEW_100" ${existing && existing.condition === 'NEW_100' ? 'selected' : ''}>Mới 100%</option>
                <option value="LIKE_NEW_90" ${!existing || existing.condition === 'LIKE_NEW_90' ? 'selected' : ''}>Như mới (90-99%)</option>
                <option value="USED_70" ${existing && existing.condition === 'USED_70' ? 'selected' : ''}>Đã sử dụng (70-89%)</option>
                <option value="OLD" ${existing && existing.condition === 'OLD' ? 'selected' : ''}>Cũ (&lt;70%)</option>
              </select>
            </div>

            <div class="form-group">
              <label>Hình ảnh thực tế (tối đa 8 ảnh — tự động nén &lt;1MB)</label>
              <div class="upload-dropzone" id="uploadDropzone">
                <div style="font-size:28px;">📸</div>
                <strong>Kéo thả nhiều ảnh vào đây hoặc nhấn để chọn ảnh</strong>
                <div style="font-size:12.5px;color:var(--text-muted);margin-top:4px;">Hỗ trợ JPG, PNG, WEBP • Lưu trữ Cloudinary / Local dự phòng</div>
                <input type="file" id="imageFileInput" accept="image/jpeg,image/png,image/webp,image/gif" multiple class="hidden" />
              </div>
              <div id="uploadStatusText" style="font-size:12.5px;color:var(--emerald);margin-top:8px;font-weight:600;"></div>
              <div class="upload-preview-grid" id="uploadPreviewGrid"></div>
            </div>

            <div class="form-group">
              <label>Mô tả chi tiết sản phẩm *</label>
              <textarea class="form-control" name="description" rows="5" required placeholder="Mô tả rõ tình trạng, phụ kiện đi kèm, địa điểm gặp mặt giao dịch tại cổng trường hoặc KTX...">${existing ? escapeHtml(existing.description) : ''}</textarea>
            </div>

            <div class="field-error hidden" id="postGeneralError" style="margin-bottom:14px;"></div>

            <div style="display:flex;gap:12px;flex-wrap:wrap;">
              <button type="submit" class="btn btn-primary btn-lg" id="submitListingBtn">${existing ? 'Lưu thay đổi' : 'Đăng tin ngay'}</button>
              <a href="${existing ? '/my-listings' : '/'}" class="btn btn-outline btn-lg" data-link>Hủy bỏ</a>
            </div>
          </form>
        </div>
      </div>
    `;

    const form = document.getElementById('postListingForm');
    const typeSelect = document.getElementById('postListingType');
    const priceInput = document.getElementById('postPriceInput');
    const priceErr = document.getElementById('postPriceError');
    const genErr = document.getElementById('postGeneralError');
    const dropzone = document.getElementById('uploadDropzone');
    const fileInput = document.getElementById('imageFileInput');
    const previewGrid = document.getElementById('uploadPreviewGrid');
    const uploadStatus = document.getElementById('uploadStatusText');

    function syncPriceInputState() {
      if (typeSelect.value === 'EXCHANGE') {
        priceInput.disabled = true;
        priceInput.value = '';
        priceInput.classList.remove('is-invalid');
        priceErr.classList.add('hidden');
      } else {
        priceInput.disabled = false;
      }
    }
    typeSelect.addEventListener('change', syncPriceInputState);
    syncPriceInputState();

    function renderPreviews() {
      previewGrid.innerHTML = uploadedUrls.map((url, idx) => `
        <div class="upload-preview-item">
          <img src="${escapeHtml(url)}" alt="Ảnh ${idx + 1}" />
          ${idx === 0 ? '<span class="cover-tag">Ảnh bìa</span>' : ''}
          <button type="button" class="remove-img" data-rm-idx="${idx}" title="Xóa ảnh">✕</button>
        </div>
      `).join('');
      previewGrid.querySelectorAll('[data-rm-idx]').forEach(btn => {
        btn.addEventListener('click', () => {
          uploadedUrls.splice(Number(btn.getAttribute('data-rm-idx')), 1);
          renderPreviews();
        });
      });
    }
    renderPreviews();

    async function handleFiles(fileList) {
      const files = Array.from(fileList || []);
      if (!files.length) return;
      if (uploadedUrls.length + files.length > 8) {
        UI.showToast('Mỗi tin chỉ được tối đa 8 ảnh', 'warning');
        return;
      }
      uploadStatus.textContent = 'Đang nén ảnh trình duyệt (<1MB) và tải lên...';
      try {
        const fd = new FormData();
        let savedMsg = [];
        for (const f of files) {
          const result = await Api.compressImageUnder1MB(f);
          fd.append('files', result.file);
          if (result.compressed) {
            savedMsg.push(`${formatBytes(result.originalBytes)} → ${formatBytes(result.finalBytes)}`);
          }
        }
        const res = await Api.request('/api/uploads/images', { method: 'POST', body: fd });
        res.urls.forEach(u => uploadedUrls.push(u));
        renderPreviews();
        uploadStatus.textContent = `✓ Đã tải lên ${res.count} ảnh (${res.provider})` + (savedMsg.length ? ` • Nén ảnh: ${savedMsg.join(', ')}` : '');
      } catch (err) {
        uploadStatus.textContent = '';
        UI.showToast(err.message, 'error');
      }
    }

    dropzone.addEventListener('click', () => fileInput.click());
    fileInput.addEventListener('change', () => { handleFiles(fileInput.files); fileInput.value = ''; });
    dropzone.addEventListener('dragover', (e) => { e.preventDefault(); dropzone.classList.add('dragover'); });
    dropzone.addEventListener('dragleave', () => dropzone.classList.remove('dragover'));
    dropzone.addEventListener('drop', (e) => {
      e.preventDefault();
      dropzone.classList.remove('dragover');
      handleFiles(e.dataTransfer.files);
    });

    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      priceInput.classList.remove('is-invalid');
      priceErr.classList.add('hidden');
      genErr.classList.add('hidden');

      const listingType = typeSelect.value;
      const rawPrice = priceInput.value.trim();

      // TC05: Red warning directly at price field if left blank in SELL mode
      if (listingType === 'SELL' && (!rawPrice || Number(rawPrice) <= 0)) {
        priceInput.classList.add('is-invalid');
        priceErr.textContent = 'Bắt buộc nhập giá bán hoặc chọn trao đổi';
        priceErr.classList.remove('hidden');
        priceInput.focus();
        return;
      }

      const payload = {
        title: form.elements.title.value.trim(),
        description: form.elements.description.value.trim(),
        categoryId: Number(form.elements.categoryId.value),
        universityId: Number(form.elements.universityId.value),
        condition: form.elements.condition.value,
        listingType,
        price: listingType === 'EXCHANGE' ? 0 : Number(rawPrice),
        imageUrls: uploadedUrls
      };

      const btn = document.getElementById('submitListingBtn');
      btn.disabled = true;
      try {
        const res = existing
          ? await Api.request('/api/products/' + existing.id, { method: 'PUT', body: JSON.stringify(payload) })
          : await Api.request('/api/products', { method: 'POST', body: JSON.stringify(payload) });

        UI.showToast(existing ? 'Cập nhật bài đăng thành công!' : 'Đăng tin thành công! Sản phẩm đã hiển thị công khai.', 'success');
        navigate('/products/' + res.id);
      } catch (err) {
        if (err.fieldErrors && err.fieldErrors.price) {
          priceInput.classList.add('is-invalid');
          priceErr.textContent = err.fieldErrors.price;
          priceErr.classList.remove('hidden');
        } else {
          genErr.textContent = err.message;
          genErr.classList.remove('hidden');
        }
      } finally {
        btn.disabled = false;
      }
    });
  }

  /* ================= Page 5: My Listings & Mark as Sold (US09 / TC11) ================= */
  async function renderMyListingsPage(activeStatus = '') {
    const app = document.getElementById('app');
    app.innerHTML = `
      <div class="container">
        <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;margin-bottom:18px;">
          <div>
            <h1 style="margin:0;font-size:24px;">Quản lý tin đăng cá nhân</h1>
            <p style="margin:4px 0 0;color:var(--text-muted);font-size:14px;">Chuyển trạng thái sang <strong>Đã bán</strong> để tự động ẩn khỏi trang tìm kiếm chung.</p>
          </div>
          <a href="/post" class="btn btn-primary" data-link>+ Đăng tin mới</a>
        </div>

        <div class="tabs" id="myListingTabs">
          <button class="tab-btn ${activeStatus === '' ? 'active' : ''}" data-status="">Tất cả</button>
          <button class="tab-btn ${activeStatus === 'AVAILABLE' ? 'active' : ''}" data-status="AVAILABLE">Đang bán</button>
          <button class="tab-btn ${activeStatus === 'SOLD' ? 'active' : ''}" data-status="SOLD">Đã bán</button>
          <button class="tab-btn ${activeStatus === 'HIDDEN' ? 'active' : ''}" data-status="HIDDEN">Đã ẩn</button>
          <button class="tab-btn ${activeStatus === 'LOCKED' ? 'active' : ''}" data-status="LOCKED">Bị khóa</button>
        </div>

        <div id="myListingsTableBox"><div class="card">Đang tải danh sách tin đăng...</div></div>
      </div>
    `;

    document.getElementById('myListingTabs').querySelectorAll('.tab-btn').forEach(btn => {
      btn.addEventListener('click', () => renderMyListingsPage(btn.getAttribute('data-status')));
    });

    try {
      const url = activeStatus ? '/api/products/my?status=' + activeStatus : '/api/products/my';
      const items = await Api.request(url);
      const box = document.getElementById('myListingsTableBox');

      box.innerHTML = UI.renderDataTable([
        {
          header: 'Sản phẩm',
          render: (p) => `
            <div class="table-item-cell">
              <img src="${escapeHtml(p.thumbnailUrl)}" alt="" />
              <div>
                <a href="/products/${p.id}" data-link style="font-weight:700;color:var(--primary);">${escapeHtml(p.title)}</a>
                <div style="font-size:12px;color:var(--text-muted);">${escapeHtml(p.code)} • ${escapeHtml(p.university.code)} • ${p.viewCount} lượt xem</div>
                ${p.status === 'LOCKED' && p.lockReason ? `<div style="font-size:12px;color:var(--danger);font-weight:600;">Lý do khóa: ${escapeHtml(p.lockReason)}</div>` : ''}
              </div>
            </div>
          `
        },
        {
          header: 'Giá / Hình thức',
          render: (p) => `<strong>${escapeHtml(formatVnd(p.price, p.listingType))}</strong>`
        },
        {
          header: 'Trạng thái',
          render: (p) => UI.statusBadge(p.status)
        },
        {
          header: 'Ngày đăng',
          render: (p) => `<span style="font-size:12.5px;color:var(--text-muted);">${escapeHtml(formatDateVn(p.createdAt))}</span>`
        },
        {
          header: 'Thao tác',
          render: (p) => {
            if (p.status === 'LOCKED') {
              return '<span style="font-size:12px;color:var(--danger);">Đã bị Admin khóa</span>';
            }
            return `
              <div style="display:flex;gap:6px;flex-wrap:wrap;">
                ${p.status === 'AVAILABLE'
                  ? `<button type="button" class="btn btn-sm btn-emerald" data-mark-sold="${p.id}">✓ Đã bán</button>`
                  : `<button type="button" class="btn btn-sm btn-outline" data-relist="${p.id}">Đăng lại</button>`}
                ${p.status === 'AVAILABLE'
                  ? `<button type="button" class="btn btn-sm btn-outline" data-hide="${p.id}">Ẩn tin</button>`
                  : ''}
                <a href="/post?edit=${p.id}" class="btn btn-sm btn-ghost" data-link>Sửa</a>
              </div>
            `;
          }
        }
      ], items, 'Bạn chưa có tin đăng nào trong mục này.');

      box.querySelectorAll('[data-mark-sold]').forEach(btn => {
        btn.addEventListener('click', () => {
          const id = btn.getAttribute('data-mark-sold');
          UI.openModal('Xác nhận đã bán sản phẩm', `
            <p style="margin:0 0 18px;">Sau khi đánh dấu <strong>Đã bán</strong>, tin đăng sẽ hiển thị nhãn xám tại hồ sơ cá nhân và tự động ẩn khỏi trang tìm kiếm công khai ngay lập tức.</p>
            <div style="display:flex;gap:10px;justify-content:flex-end;">
              <button type="button" class="btn btn-outline" id="cancelSoldBtn">Hủy</button>
              <button type="button" class="btn btn-emerald" id="confirmSoldBtn">Xác nhận Đã bán</button>
            </div>
          `, () => {
            document.getElementById('cancelSoldBtn').onclick = UI.closeModal;
            document.getElementById('confirmSoldBtn').onclick = async () => {
              await changeMyListingStatus(id, 'SOLD', activeStatus);
            };
          });
        });
      });

      box.querySelectorAll('[data-relist]').forEach(btn => {
        btn.addEventListener('click', () => changeMyListingStatus(btn.getAttribute('data-relist'), 'AVAILABLE', activeStatus));
      });
      box.querySelectorAll('[data-hide]').forEach(btn => {
        btn.addEventListener('click', () => changeMyListingStatus(btn.getAttribute('data-hide'), 'HIDDEN', activeStatus));
      });
    } catch (err) {
      UI.showToast(err.message, 'error');
    }
  }

  async function changeMyListingStatus(id, newStatus, activeTab) {
    try {
      await Api.request(`/api/products/${id}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status: newStatus })
      });
      UI.closeModal();
      const label = newStatus === 'SOLD' ? 'Đã bán' : (newStatus === 'HIDDEN' ? 'Đã ẩn' : 'Đang bán');
      UI.showToast('Đã cập nhật trạng thái tin sang "' + label + '"', 'success');
      renderMyListingsPage(activeTab);
    } catch (err) {
      UI.showToast(err.message, 'error');
    }
  }

  /* ================= Page 6: Profile & Notifications (US04 & TC13) ================= */
  async function renderProfilePage() {
    const app = document.getElementById('app');
    const [profile, notifData] = await Promise.all([
      Api.request('/api/profile'),
      Api.request('/api/profile/notifications')
    ]);
    state.user = profile;
    state.unreadNotifications = notifData.unreadCount || 0;
    Api.setSession(Api.getToken(), profile);
    renderNavbar();

    let avatarUrl = profile.avatarUrl || '';

    app.innerHTML = `
      <div class="container" style="max-width:980px;">
        <div class="detail-grid" style="grid-template-columns:minmax(0,1.1fr) minmax(0,1fr);">
          <!-- Left: Edit Profile Form (US04) -->
          <div class="card">
            <h1 style="margin:0 0 6px;font-size:22px;">Hồ sơ cá nhân sinh viên</h1>
            <p style="margin:0 0 18px;color:var(--text-muted);font-size:13.5px;">Email đã xác thực: <strong>${escapeHtml(profile.email)}</strong> (${escapeHtml(profile.role)})</p>

            <div style="display:flex;align-items:center;gap:16px;margin-bottom:18px;">
              <div id="profileAvatarPreview">${UI.renderAvatar(profile.fullName, avatarUrl)}</div>
              <div>
                <button type="button" class="btn btn-outline btn-sm" id="changeAvatarBtn">Đổi ảnh đại diện</button>
                <input type="file" id="avatarFileInput" accept="image/*" class="hidden" />
                <div style="font-size:12px;color:var(--text-muted);margin-top:4px;">Ảnh sẽ được tự động nén &lt;1MB</div>
              </div>
            </div>

            <form id="profileForm">
              <div class="form-group">
                <label>Họ và tên *</label>
                <input type="text" class="form-control" name="fullName" required value="${escapeHtml(profile.fullName)}" />
              </div>
              <div class="form-group">
                <label>Số điện thoại liên hệ / Zalo (10 chữ số)</label>
                <input type="tel" class="form-control" name="phone" value="${escapeHtml(profile.phone || '')}" placeholder="09xxxxxxxx" />
              </div>
              <div class="form-group">
                <label>Trường Đại học</label>
                <select class="form-control" name="universityId">
                  ${state.universities.map(u => `<option value="${u.id}" ${profile.university && profile.university.id === u.id ? 'selected' : ''}>${escapeHtml(u.name)} (${escapeHtml(u.code)})</option>`).join('')}
                </select>
              </div>
              <div class="field-error hidden" id="profileErr" style="margin-bottom:12px;"></div>
              <button type="submit" class="btn btn-primary btn-lg btn-block">Lưu cập nhật hồ sơ</button>
            </form>
          </div>

          <!-- Right: Notifications Inbox (receives Admin Lock reason per TC13) -->
          <div class="card">
            <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:14px;">
              <h2 style="margin:0;font-size:18px;">🔔 Thông báo (${notifData.unreadCount} chưa đọc)</h2>
              ${notifData.unreadCount > 0 ? '<button type="button" class="btn btn-sm btn-ghost" id="markAllReadBtn">Đánh dấu đã đọc</button>' : ''}
            </div>
            <div id="notifList">
              ${(notifData.items || []).length === 0
                ? '<p style="color:var(--text-muted);font-size:14px;">Chưa có thông báo mới nào.</p>'
                : notifData.items.map(n => `
                  <div style="padding:12px;border-radius:10px;border:1px solid ${n.read ? 'var(--border)' : '#93c5fd'};background:${n.read ? 'var(--surface)' : 'var(--primary-soft)'};margin-bottom:10px;">
                    <div style="font-weight:700;font-size:14px;color:${n.type === 'PRODUCT_LOCKED' ? 'var(--danger)' : 'var(--text)'};">${escapeHtml(n.title)}</div>
                    <div style="font-size:13px;color:var(--text-secondary);margin:4px 0;">${escapeHtml(n.message)}</div>
                    <div style="font-size:11.5px;color:var(--text-muted);">${escapeHtml(formatDateVn(n.createdAt))}</div>
                  </div>
                `).join('')}
            </div>
          </div>
        </div>
      </div>
    `;

    const avatarInput = document.getElementById('avatarFileInput');
    document.getElementById('changeAvatarBtn').onclick = () => avatarInput.click();
    avatarInput.onchange = async () => {
      const f = avatarInput.files[0];
      if (!f) return;
      try {
        const compressed = await Api.compressImageUnder1MB(f);
        const fd = new FormData();
        fd.append('files', compressed.file);
        const res = await Api.request('/api/uploads/images', { method: 'POST', body: fd });
        avatarUrl = res.urls[0];
        document.getElementById('profileAvatarPreview').innerHTML = UI.renderAvatar(profile.fullName, avatarUrl);
        UI.showToast('Đã tải ảnh đại diện mới! Nhấn "Lưu cập nhật hồ sơ" để xác nhận.', 'info');
      } catch (err) {
        UI.showToast(err.message, 'error');
      }
    };

    const markAllBtn = document.getElementById('markAllReadBtn');
    if (markAllBtn) {
      markAllBtn.onclick = async () => {
        await Api.request('/api/profile/notifications/read-all', { method: 'PATCH' });
        UI.showToast('Đã đánh dấu tất cả thông báo đã đọc', 'success');
        renderProfilePage();
      };
    }

    const form = document.getElementById('profileForm');
    const errEl = document.getElementById('profileErr');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      errEl.classList.add('hidden');
      try {
        const updated = await Api.request('/api/profile', {
          method: 'PUT',
          body: JSON.stringify({
            fullName: form.elements.fullName.value.trim(),
            phone: form.elements.phone.value.trim(),
            universityId: Number(form.elements.universityId.value),
            avatarUrl: avatarUrl || null
          })
        });
        state.user = updated;
        Api.setSession(Api.getToken(), updated);
        renderNavbar();
        UI.showToast('Cập nhật hồ sơ cá nhân thành công!', 'success');
      } catch (err) {
        errEl.textContent = err.message;
        errEl.classList.remove('hidden');
      }
    });
  }

  /* ================= Page 7: Admin Portal — RBAC 403, Moderation & Chart.js Stats (US11, US12 / TC13, TC14, TC15) ================= */
  async function renderAdminDashboardPage(activeTab = 'stats', statsRange = '30d') {
    // TC14: Student trying to access /admin/dashboard -> show 403 Forbidden and redirect Home!
    if (!state.user) {
      UI.showBanner('401 Unauthorized: Vui lòng đăng nhập tài khoản Quản trị viên (Admin) để truy cập cổng quản trị.');
      navigate('/login?next=' + encodeURIComponent('/admin/dashboard'));
      return;
    }

    // Verify with live backend RBAC middleware as well (never trust frontend only!)
    try {
      await Api.request('/api/admin/stats?range=' + encodeURIComponent(statsRange));
    } catch (err) {
      if (err.status === 403) {
        UI.showBanner('403 Forbidden: Tài khoản sinh viên (STUDENT) không có quyền truy cập /admin/dashboard.');
        UI.showToast('403 Forbidden: Truy cập bị chặn bởi phân quyền RBAC!', 'error');
        navigate('/');
        return;
      }
      UI.showToast(err.message, 'error');
      return;
    }

    const app = document.getElementById('app');
    app.innerHTML = `
      <div class="container">
        <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;margin-bottom:18px;">
          <div>
            <span class="badge badge-available" style="margin-bottom:6px;">🛡️ RBAC ADMIN VERIFIED</span>
            <h1 style="margin:0;font-size:24px;">Cổng Quản trị &amp; Thống kê UniTrade</h1>
          </div>
          <a href="/swagger-ui.html" target="_blank" class="btn btn-outline btn-sm">📄 Swagger API Docs</a>
        </div>

        <div class="tabs" id="adminTabs">
          <button class="tab-btn ${activeTab === 'stats' ? 'active' : ''}" data-tab="stats">📊 Thống kê &amp; Báo cáo (Chart.js)</button>
          <button class="tab-btn ${activeTab === 'reports' ? 'active' : ''}" data-tab="reports">🚩 Kiểm duyệt Báo cáo vi phạm</button>
          <button class="tab-btn ${activeTab === 'products' ? 'active' : ''}" data-tab="products">📦 Quản lý Bài đăng</button>
          <button class="tab-btn ${activeTab === 'users' ? 'active' : ''}" data-tab="users">👥 Quản lý Tài khoản</button>
        </div>

        <div id="adminTabContent"><div class="card">Đang tải dữ liệu quản trị...</div></div>
      </div>
    `;

    document.getElementById('adminTabs').querySelectorAll('.tab-btn').forEach(btn => {
      btn.addEventListener('click', () => renderAdminDashboardPage(btn.getAttribute('data-tab'), statsRange));
    });

    if (activeTab === 'stats') {
      await loadAdminStatsTab(statsRange);
    } else if (activeTab === 'reports') {
      await loadAdminReportsTab();
    } else if (activeTab === 'products') {
      await loadAdminProductsTab();
    } else if (activeTab === 'users') {
      await loadAdminUsersTab();
    }
  }

  async function loadAdminStatsTab(range) {
    destroyCharts();
    const box = document.getElementById('adminTabContent');
    const stats = await Api.request('/api/admin/stats?range=' + encodeURIComponent(range));

    box.innerHTML = `
      <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:10px;margin-bottom:16px;">
        <div style="font-size:13px;color:var(--text-muted);">
          Múi giờ thống kê: <strong>${escapeHtml(stats.timezone)}</strong> • Số liệu đồng bộ trực tiếp 100% từ CSDL
        </div>
        <div class="quick-chips">
          <button type="button" class="chip ${range === '7d' ? 'active' : ''}" data-range="7d">7 ngày qua</button>
          <button type="button" class="chip ${range === '30d' ? 'active' : ''}" data-range="30d">30 ngày qua</button>
          <button type="button" class="chip ${range === 'weekly' ? 'active' : ''}" data-range="weekly">Theo tuần (8 tuần)</button>
        </div>
      </div>

      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-label">Tổng tin đăng hệ thống</div>
          <div class="kpi-value">${stats.totalProducts.toLocaleString('vi-VN')}</div>
          <div class="kpi-sub">Đang bán: ${stats.availableProducts} • Bị khóa: ${stats.lockedProducts}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">Tỷ lệ giao dịch thành công</div>
          <div class="kpi-value">${stats.soldRatePercent}%</div>
          <div class="kpi-sub">${stats.soldProducts} bài đã đánh dấu Đã bán</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">Sinh viên (.edu.vn)</div>
          <div class="kpi-value">${stats.totalStudents}</div>
          <div class="kpi-sub" style="color:${stats.lockedUsers > 0 ? 'var(--danger)' : 'var(--emerald)'};">Bị khóa: ${stats.lockedUsers} tài khoản</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">Báo cáo chờ kiểm duyệt</div>
          <div class="kpi-value" style="color:${stats.pendingReports > 0 ? 'var(--danger)' : 'var(--emerald)'};">${stats.pendingReports}</div>
          <div class="kpi-sub" style="color:var(--danger);">${stats.highPriorityProducts} tin chạm ngưỡng ≥3 báo cáo</div>
        </div>
      </div>

      <div class="charts-grid">
        <div class="card">
          <h3 style="margin:0 0 14px;font-size:16px;">📈 Lượng tin đăng mới (${range === 'weekly' ? 'theo tuần' : range === '7d' ? '7 ngày qua' : '30 ngày qua'})</h3>
          <div class="chart-box"><canvas id="trendChart"></canvas></div>
        </div>
        <div class="card">
          <h3 style="margin:0 0 14px;font-size:16px;">🍩 Cơ cấu danh mục sản phẩm</h3>
          <div class="chart-box"><canvas id="categoryChart"></canvas></div>
        </div>
      </div>

      <div class="card">
        <h3 style="margin:0 0 14px;font-size:16px;">🏫 Phân bố tin đăng theo 12 Trường Đại học Hà Nội</h3>
        <div class="chart-box" style="height:280px;"><canvas id="uniChart"></canvas></div>
      </div>
    `;

    box.querySelectorAll('[data-range]').forEach(btn => {
      btn.addEventListener('click', () => loadAdminStatsTab(btn.getAttribute('data-range')));
    });

    if (typeof window.Chart === 'undefined') {
      UI.showToast('Thư viện Chart.js đang tải, vui lòng thử lại sau giây lát', 'warning');
      return;
    }

    const palette = ['#2563eb', '#059669', '#d97706', '#7c3aed', '#db2777', '#0284c7', '#dc2626', '#0d9488'];

    state.charts.push(new Chart(document.getElementById('trendChart'), {
      type: 'bar',
      data: {
        labels: stats.listingsTrend.map(p => p.label),
        datasets: [{
          label: 'Tin đăng mới',
          data: stats.listingsTrend.map(p => p.count),
          backgroundColor: 'rgba(37, 99, 235, 0.82)',
          borderRadius: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
      }
    }));

    state.charts.push(new Chart(document.getElementById('categoryChart'), {
      type: 'doughnut',
      data: {
        labels: stats.categoryBreakdown.map(c => `${c.categoryName} (${c.percentage}%)`),
        datasets: [{
          data: stats.categoryBreakdown.map(c => c.count),
          backgroundColor: palette
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { position: 'bottom', labels: { boxWidth: 12, font: { size: 11 } } } }
      }
    }));

    state.charts.push(new Chart(document.getElementById('uniChart'), {
      type: 'bar',
      data: {
        labels: stats.universityBreakdown.map(u => u.universityCode),
        datasets: [{
          label: 'Số tin đăng',
          data: stats.universityBreakdown.map(u => u.count),
          backgroundColor: 'rgba(5, 150, 105, 0.82)',
          borderRadius: 6
        }]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
      }
    }));
  }

  async function loadAdminReportsTab(filterMode = 'PENDING') {
    const box = document.getElementById('adminTabContent');
    let url = '/api/admin/reports';
    if (filterMode === 'PENDING') url += '?status=PENDING';
    if (filterMode === 'THRESHOLD') url += '?status=PENDING&thresholdOnly=true';

    const reports = await Api.request(url);
    box.innerHTML = `
      <div style="display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:10px;margin-bottom:14px;">
        <div class="quick-chips">
          <button type="button" class="chip ${filterMode === 'PENDING' ? 'active' : ''}" data-rf="PENDING">Chờ duyệt</button>
          <button type="button" class="chip ${filterMode === 'THRESHOLD' ? 'active' : ''}" data-rf="THRESHOLD">🔥 Ngưỡng cảnh báo (≥3 báo cáo)</button>
          <button type="button" class="chip ${filterMode === 'ALL' ? 'active' : ''}" data-rf="ALL">Tất cả lịch sử</button>
        </div>
        <span style="font-size:13px;color:var(--text-muted);">Hiển thị <strong>${reports.length}</strong> báo cáo</span>
      </div>
      <div id="adminReportsTable"></div>
    `;

    box.querySelectorAll('[data-rf]').forEach(btn => {
      btn.addEventListener('click', () => loadAdminReportsTab(btn.getAttribute('data-rf')));
    });

    const tableBox = document.getElementById('adminReportsTable');
    tableBox.innerHTML = UI.renderDataTable([
      {
        header: 'Mã & Tin bị báo cáo',
        render: (r) => `
          <div class="table-item-cell">
            <img src="${escapeHtml(r.productThumbnail)}" alt="" />
            <div>
              <div><strong>${escapeHtml(r.code)}</strong> • <a href="/products/${r.productId}" data-link style="color:var(--primary);font-weight:700;">${escapeHtml(r.productTitle)}</a></div>
              <div style="font-size:12px;color:var(--text-muted);">Mã tin: ${escapeHtml(r.productCode)} • Người bán: ${escapeHtml(r.sellerName)} (${escapeHtml(r.sellerEmail)})</div>
              <div style="margin-top:4px;display:flex;gap:6px;flex-wrap:wrap;">
                ${UI.statusBadge(r.productStatus)}
                ${r.reachedThreshold ? `<span class="badge badge-threshold">⚠️ ${r.totalReportsOnProduct} báo cáo (≥3)</span>` : `<span class="tag-soft">${r.totalReportsOnProduct} báo cáo</span>`}
              </div>
            </div>
          </div>
        `
      },
      {
        header: 'Lý do & Nội dung tố cáo',
        render: (r) => `
          <div><strong>${escapeHtml(r.reasonLabel)}</strong></div>
          <div style="font-size:12.5px;color:var(--text-secondary);max-width:280px;">${escapeHtml(r.description)}</div>
          <div style="font-size:11.5px;color:var(--text-muted);margin-top:3px;">Người báo cáo: ${escapeHtml(r.reporterEmail)} • ${escapeHtml(formatDateVn(r.createdAt))}</div>
        `
      },
      {
        header: 'Trạng thái',
        render: (r) => UI.reportStatusBadge(r.status)
      },
      {
        header: 'Xử lý (Admin)',
        render: (r) => r.status !== 'PENDING'
          ? `<span style="font-size:12px;color:var(--text-muted);">${escapeHtml(r.adminNote || 'Đã xử lý')}</span>`
          : `
            <div style="display:flex;flex-direction:column;gap:6px;">
              <button type="button" class="btn btn-sm btn-danger" data-lock-report="${r.id}">🔒 Khóa tin</button>
              <button type="button" class="btn btn-sm btn-outline" data-dismiss-report="${r.id}">Bỏ qua</button>
            </div>
          `
      }
    ], reports, 'Không có báo cáo vi phạm nào trong mục này.');

    tableBox.querySelectorAll('[data-lock-report]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const rid = btn.getAttribute('data-lock-report');
        try {
          const res = await Api.request(`/api/admin/reports/${rid}/lock-product`, {
            method: 'POST',
            body: JSON.stringify({ reason: 'Bài đăng vi phạm quy định cộng đồng UniTrade (đã xác minh báo cáo vi phạm)' })
          });
          UI.showToast(res.message, 'success');
          loadAdminReportsTab(filterMode);
        } catch (err) {
          UI.showToast(err.message, 'error');
        }
      });
    });

    tableBox.querySelectorAll('[data-dismiss-report]').forEach(btn => {
      btn.addEventListener('click', async () => {
        const rid = btn.getAttribute('data-dismiss-report');
        try {
          const res = await Api.request(`/api/admin/reports/${rid}/dismiss`, {
            method: 'POST',
            body: JSON.stringify({ reason: 'Không đủ căn cứ vi phạm' })
          });
          UI.showToast(res.message, 'info');
          loadAdminReportsTab(filterMode);
        } catch (err) {
          UI.showToast(err.message, 'error');
        }
      });
    });
  }

  async function loadAdminProductsTab(page = 0) {
    const box = document.getElementById('adminTabContent');
    const data = await Api.request(`/api/admin/products?page=${page}&size=15`);

    box.innerHTML = UI.renderDataTable([
      {
        header: 'Bài đăng',
        render: (p) => `
          <div class="table-item-cell">
            <img src="${escapeHtml(p.thumbnailUrl)}" alt="" />
            <div>
              <a href="/products/${p.id}" data-link style="font-weight:700;color:var(--primary);">${escapeHtml(p.title)}</a>
              <div style="font-size:12px;color:var(--text-muted);">${escapeHtml(p.code)} • ${escapeHtml(p.university.code)} • ${escapeHtml(p.sellerName)}</div>
            </div>
          </div>
        `
      },
      { header: 'Giá', render: (p) => `<strong>${escapeHtml(formatVnd(p.price, p.listingType))}</strong>` },
      { header: 'Trạng thái', render: (p) => UI.statusBadge(p.status) },
      {
        header: 'Thao tác',
        render: (p) => p.status === 'LOCKED'
          ? `<button type="button" class="btn btn-sm btn-emerald" data-unlock-p="${p.id}">Mở khóa</button>`
          : `<button type="button" class="btn btn-sm btn-danger" data-lock-p="${p.id}">Khóa tin</button>`
      }
    ], data.content, 'Không có bài đăng nào.');

    box.querySelectorAll('[data-lock-p]').forEach(btn => {
      btn.addEventListener('click', async () => {
        await Api.request(`/api/admin/products/${btn.getAttribute('data-lock-p')}/lock`, {
          method: 'POST',
          body: JSON.stringify({ reason: 'Vi phạm quy định kiểm duyệt UniTrade' })
        });
        UI.showToast('Đã khóa bài đăng thành công', 'success');
        loadAdminProductsTab(page);
      });
    });
    box.querySelectorAll('[data-unlock-p]').forEach(btn => {
      btn.addEventListener('click', async () => {
        await Api.request(`/api/admin/products/${btn.getAttribute('data-unlock-p')}/unlock`, { method: 'POST' });
        UI.showToast('Đã mở khóa bài đăng', 'success');
        loadAdminProductsTab(page);
      });
    });
  }

  async function loadAdminUsersTab() {
    const box = document.getElementById('adminTabContent');
    const users = await Api.request('/api/admin/users');

    box.innerHTML = UI.renderDataTable([
      {
        header: 'Sinh viên',
        render: (u) => `
          <div style="display:flex;align-items:center;gap:10px;">
            ${UI.renderAvatar(u.fullName, u.avatarUrl)}
            <div>
              <div style="font-weight:700;">${escapeHtml(u.fullName)}</div>
              <div style="font-size:12px;color:var(--text-muted);">${escapeHtml(u.email)}</div>
            </div>
          </div>
        `
      },
      { header: 'Trường ĐH', render: (u) => escapeHtml(u.university ? u.university.shortName : '—') },
      { header: 'SĐT', render: (u) => escapeHtml(u.phone || 'Chưa cập nhật') },
      { header: 'Vai trò', render: (u) => `<span class="tag-soft">${escapeHtml(u.role)}</span>` },
      {
        header: 'Trạng thái',
        render: (u) => u.status === 'ACTIVE'
          ? '<span class="badge badge-available">Hoạt động</span>'
          : '<span class="badge badge-locked">Đã khóa</span>'
      },
      {
        header: 'Thao tác',
        render: (u) => {
          if (u.role === 'ADMIN') return '<span style="font-size:12px;color:var(--text-muted);">Admin hệ thống</span>';
          return u.status === 'ACTIVE'
            ? `<button type="button" class="btn btn-sm btn-danger" data-lock-u="${u.id}">Khóa tài khoản</button>`
            : `<button type="button" class="btn btn-sm btn-emerald" data-unlock-u="${u.id}">Mở khóa</button>`;
        }
      }
    ], users, 'Chưa có tài khoản nào.');

    box.querySelectorAll('[data-lock-u]').forEach(btn => {
      btn.addEventListener('click', async () => {
        await Api.request(`/api/admin/users/${btn.getAttribute('data-lock-u')}/lock`, {
          method: 'POST',
          body: JSON.stringify({ reason: 'Tài khoản vi phạm nhiều lần trên UniTrade' })
        });
        UI.showToast('Đã khóa tài khoản & chặn phiên JWT ngay lập tức', 'success');
        loadAdminUsersTab();
      });
    });
    box.querySelectorAll('[data-unlock-u]').forEach(btn => {
      btn.addEventListener('click', async () => {
        await Api.request(`/api/admin/users/${btn.getAttribute('data-unlock-u')}/unlock`, { method: 'POST' });
        UI.showToast('Đã mở khóa tài khoản sinh viên', 'success');
        loadAdminUsersTab();
      });
    });
  }

  document.addEventListener('DOMContentLoaded', init);
})();
