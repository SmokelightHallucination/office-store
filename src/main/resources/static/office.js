const screen = document.querySelector('#screen');
const message = document.querySelector('#message');
const money = value => new Intl.NumberFormat('ru-RU', {style:'currency', currency:'RUB', maximumFractionDigits:2}).format(value);
const categories = {MFP:'МФУ', PRINTER:'Принтер', CARTRIDGE:'Картридж'};
const statuses = {NEW:'Новый', READY:'Готов к выдаче', ISSUED:'Выдан'};
const esc = value => String(value).replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
let cart = JSON.parse(localStorage.getItem('office.cart') || '{}');
let revision = 0;
async function api(path, method = 'GET', data) {
    const response = await fetch('/api/' + path, {method, headers:{'Content-Type':'application/json','X-Office-Request':'1'},body:JSON.stringify(data)});
    if (!response.ok) {
        const problem = await response.json().catch(() => ({}));
        throw Object.assign(new Error(problem.detail || 'Ошибка запроса (' + response.status + ')'), {status:response.status});
    }
    return response.status === 204 ? null : response.json();
}
function save() {
    localStorage.setItem('office.cart', JSON.stringify(cart));
    document.querySelector('#count').textContent = Object.values(cart).reduce((a,b) => a+b, 0);
}
function productImage(product) {
    if (!Object.hasOwn(categories, product.category)) return '';
    return `<img class="product-photo" src="/images/${product.category.toLowerCase()}.webp" alt="" width="420" height="280">`;
}
function tile(p) {
    return `<article class="tile">${productImage(p)}<small>${esc(categories[p.category] || p.category)}</small><h2><a href="#product/${p.id}">${esc(p.name)}</a></h2><span>В наличии · ${p.stock} шт.</span><strong>${money(p.price)}</strong><button data-add="${p.id}" data-max="${p.stock}" ${p.stock ? '' : 'disabled'}>В корзину</button><span class="stock-note" role="status"></span></article>`;
}
const grid = products => products.length ? '<div class="grid">'+products.map(tile).join('')+'</div>' : '<p>Товары не найдены.</p>';
async function render() {
    const current = ++revision;
    const [page,id] = location.hash.slice(1).split('/');
    let html;
    if (page === 'product') {
        const {product, specifications, compatible} = await api('products/'+id+'/card');
        const rows = specifications.map(s => `<div><dt>${esc(s.label)}</dt><dd>${esc(s.value)}</dd></div>`).join('');
        const title = product.category === 'CARTRIDGE' ? 'Подходит для устройств' : 'Совместимые картриджи';
        html = `<a href="#catalog">← Каталог</a><section class="product-sheet">${productImage(product)}
            <small>${esc(categories[product.category] || product.category)}</small><h1>${esc(product.name)}</h1>
            <dl class="specs">${rows}</dl><div class="row"><strong>${money(product.price)}</strong>
            <span>В наличии · ${product.stock} шт.</span>
            <button data-add="${product.id}" data-max="${product.stock}" ${product.stock ? '' : 'disabled'}>В корзину</button><span class="stock-note" role="status"></span></div>
            </section>` + (compatible.length ? '<h2>'+title+'</h2>'+grid(compatible) : '');
    } else if (page === 'cart') {
        const products = await api('products');
        const items = products.filter(p => cart[p.id]);
        html = '<h1>Корзина</h1>'+ (items.length ? items.map(p => `<div class="line"><strong>${esc(p.name)}</strong><div class="row"><label>Количество<input data-qty="${p.id}" type="number" min="1" max="${p.stock}" aria-describedby="stock-${p.id}" value="${cart[p.id]}"></label><span>${money(p.price * cart[p.id])}</span><button data-remove="${p.id}">Удалить</button><span class="stock-note" id="stock-${p.id}" role="status">${cart[p.id] > p.stock ? `Осталось ${p.stock} шт. Измените количество или удалите товар.` : ''}</span></div></div>`).join('')+`<h2>Итого ${money(items.reduce((sum,p)=>sum+p.price*cart[p.id],0))}</h2><form id="checkout"><label>Имя<input name="customerName" maxlength="100" required></label><label>Телефон<input type="tel" name="phone" pattern="[+]?[0-9]{10,15}" placeholder="+79000000000" required></label><button>Заказать самовывоз</button></form>` : '<p>Корзина пуста.</p><a href="#catalog">Перейти в каталог</a>');
    } else if (page === 'receipt') {
        const r = await api('orders/'+id);
        html = `<h1>Заказ на самовывоз</h1><div class="panel"><p>Номер заказа · ${esc(r.id)}</p><h2>${statuses[r.status]} · ${money(r.total)}</h2><p>Сохраните ссылку, чтобы проверить статус заказа.</p></div>`;
    } else if (page === 'manager') {
        try {
            const orders = await api('manager/orders');
            const products = await api('products');
            html = '<h1>Рабочее место менеджера</h1><button id="logout">Выйти</button><h2>Последние заказы</h2>'+ (orders.map(o=>`<div class="line"><a href="#order/${o.id}">${esc(o.customerName)} · ${money(o.total)}</a> — ${statuses[o.status]}</div>`).join('') || '<p>Заказов пока нет.</p>')+'<h2>Товары</h2>'+products.map(p=>`<article class="panel"><strong>${esc(p.name)}</strong><form data-price="${p.id}"><label>Цена, ₽<input name="price" type="number" min="0" step=".01" value="${p.price}" required></label><button>Сохранить цену</button></form><form data-stock="${p.id}" data-expected="${p.stock}"><label>Остаток, шт.<input name="stock" type="number" min="0" value="${p.stock}" required></label><button>Сохранить остаток</button></form></article>`).join('');
        } catch (e) {
            if (e.status !== 401) throw e;
            html='<h1>Вход для сотрудников</h1><form id="login"><label>Пароль менеджера<input type="password" name="password" autocomplete="current-password" required></label><button>Войти</button></form>';
        }
    } else if (page === 'order') {
        const d = await api('manager/orders/'+id);
        const next = {NEW:'READY',READY:'ISSUED'}[d.order.status];
        html = `<a href="#manager">← К заказам</a><h1>Заказ на сборку</h1><div class="panel"><p>${esc(d.order.customerName)} · ${esc(d.order.phone)}</p><h2>${statuses[d.order.status]}</h2>${d.items.map(i=>`<p>${esc(i.name)} · ${i.quantity} × ${money(i.unitPrice)}</p>`).join('')}<strong>Итого ${money(d.order.total)}</strong></div>`+(next ? `<button data-status="${next}" data-order="${id}">${statuses[next]}</button>` : '');
    } else {
        const query = new URLSearchParams(location.hash.split('?')[1] || '');
        const products = await api('products?'+query);
        html = `<div class="hero"><h1>Магазин оргтехники</h1><p>Принтеры, МФУ и совместимые картриджи</p></div><form id="filters"><label>Категория<select name="category"><option value="">Все товары</option>${Object.entries(categories).map(([v,n])=>`<option value="${v}" ${query.get('category')===v?'selected':''}>${n}</option>`).join('')}</select></label><label class="availability"><input type="checkbox" name="inStock" value="true" ${query.get('inStock') === 'true' ? 'checked' : ''}> Только в наличии</label><button>Применить фильтры</button></form>`+grid(products);
    }
    if (revision === current) screen.innerHTML = html;
}
function report(e) {message.textContent = e.message;}
screen.addEventListener('click', async event => {
    const b = event.target.closest('button');
    if (!b) return;
    try {
        if (b.dataset.add) {
            const key=b.dataset.add;
            if ((cart[key] || 0) >= Number(b.dataset.max)) {
                b.nextElementSibling.textContent = `Доступно ${b.dataset.max} шт. В корзине уже ${cart[key]} шт.`;
                return;
            }
            cart[key]=(cart[key] || 0)+1;
            save(); message.textContent='Товар добавлен в корзину.';
        } else if (b.dataset.remove) {
            delete cart[b.dataset.remove]; save(); await render();
        } else if (b.id === 'logout') {
            await api('manager/session','DELETE'); await render();
        } else if (b.dataset.status) {
            await api('manager/orders/'+b.dataset.order+'/status','PUT',{status:b.dataset.status}); await render();
        }
    } catch(e) {report(e);}
});
screen.addEventListener('input', event => {
    const field = event.target;
    if (!field.dataset.qty) return;
    const hint = document.getElementById('stock-' + field.dataset.qty);
    hint.textContent = field.validity.rangeOverflow ? `Доступно только ${field.max} шт. Уменьшите количество.` : '';
});
screen.addEventListener('change', async event => {
    const input=event.target;
    if (!input.dataset.qty) return;
    if (input.validity.rangeOverflow) document.getElementById('stock-' + input.dataset.qty).textContent = `Доступно только ${input.max} шт. В корзине осталось ${cart[input.dataset.qty]} шт.`;
    if (!input.validity.valid || !Number.isSafeInteger(input.valueAsNumber)) {input.value=cart[input.dataset.qty];return;}
    cart[input.dataset.qty]=input.valueAsNumber; save(); await render().catch(report);
});
screen.addEventListener('submit', async event => {
    event.preventDefault();
    const f=event.target, data=Object.fromEntries(new FormData(f)), button=f.querySelector('button');
    if (button.disabled) return;
    button.disabled=true; message.textContent='';
    try {
        if (f.id==='filters') {
            data.search = document.querySelector('#nav-search input').value.trim();
            location.hash='catalog?'+new URLSearchParams(data);
        }
        if (f.id==='checkout') {
            data.items=Object.entries(cart).map(([id,quantity])=>({productId:Number(id),quantity}));
            const payload = JSON.stringify(data);
            let attempt = JSON.parse(sessionStorage.getItem('office.checkout') || 'null');
            if (!attempt || attempt.payload !== payload) {
                attempt = {payload, key: crypto.randomUUID()};
                sessionStorage.setItem('office.checkout', JSON.stringify(attempt));
            }
            data.checkoutKey = attempt.key;
            const receipt=await api('orders','POST',data);
            sessionStorage.removeItem('office.checkout');
            cart={};save();location.hash='receipt/'+receipt.id;
        }
        if (f.id==='login') {await api('manager/session','POST',data);await render();}
        if (f.dataset.price) {await api('manager/products/'+f.dataset.price+'/price','PUT',{price:Number(data.price)});await render();}
        if (f.dataset.stock) {await api('manager/products/'+f.dataset.stock+'/stock','PUT',{stock:Number(data.stock),expectedStock:Number(f.dataset.expected)});await render();}
    } catch(e) {report(e); if (e.status===409 && f.dataset.stock) await render().catch(report);}
    finally {button.disabled=false;}
});
const searchForm = document.querySelector('#nav-search');
searchForm.addEventListener('submit', event => {
    event.preventDefault();
    const filters = document.querySelector('#filters');
    const query = filters ? new URLSearchParams(new FormData(filters)) : new URLSearchParams();
    query.set('search', searchForm.elements.search.value.trim());
    location.hash = 'catalog?' + query;
});
function navigate() {
    searchForm.elements.search.value = new URLSearchParams(location.hash.split('?')[1]).get('search') || '';message.textContent='';screen.replaceChildren();render().catch(report);}
window.addEventListener('hashchange',navigate);
save();navigate();
