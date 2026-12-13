/* Interactive layout review. All connections, messages and terminal output are local demo data. */
(() => {
  'use strict';
  const app = document.querySelector('#app');
  const overlay = document.querySelector('#overlay-root');
  // Pick once per launch, so navigation and alert changes keep the same artwork.
  const artwork = Math.random() < 0.5 ? 'painting' : 'gif';
  const paths = {
    link: '<path d="m10 13 4-4m-6 7-1 1a4 4 0 0 1-6-6l4-4a4 4 0 0 1 6 0m2 1 1-1a4 4 0 0 1 6 6l-4 4a4 4 0 0 1-6 0"/>',
    arrow: '<path d="M5 12h14m-5-5 5 5-5 5"/>',
    back: '<path d="m14 6-6 6 6 6"/>',
    down: '<path d="m6 9 6 6 6-6"/>',
    terminal: '<rect x="3" y="4" width="18" height="16" rx="3"/><path d="m7 9 3 3-3 3m6 0h4"/>',
    phone: '<rect x="6" y="2" width="12" height="20" rx="3"/><path d="M10 18h4m-4-13h4"/>',
    tablet: '<rect x="4" y="2" width="16" height="20" rx="3"/><path d="M11 18h2"/>',
    monitor: '<rect x="2" y="3" width="20" height="14" rx="2"/><path d="M8 21h8m-4-4v4"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    bell: '<path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9m-11 3h2m-6 5a2 2 0 0 0 4 0"/>',
    settings: '<path d="m9 3 1-1h4l1 3 3 1 3 1v4l-2 2v3l-2 2h-3l-2 3H8l-1-3-3-1-2-3v-3l3-2V6l4-3Z"/><circle cx="12" cy="12" r="3"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    refresh: '<path d="M20 7v5h-5M4 17v-5h5m-4-4a8 8 0 0 1 13-3l2 3M4 16l2 3a8 8 0 0 0 13-3"/>',
    shield: '<path d="m12 2 8 3v6c0 5-8 11-8 11S4 16 4 11V5l8-3Z"/><path d="m8 11 3 3 5-5"/>',
    check: '<path d="m5 12 4 4L19 6"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    wifi: '<path d="M2 8a16 16 0 0 1 20 0M5 12a11 11 0 0 1 14 0m-11 4a6 6 0 0 1 8 0"/><circle cx="12" cy="20" r=".5"/>',
    cloud: '<path d="M6 18a5 5 0 0 1-1-10 7 7 0 0 1 13-1 5.5 5.5 0 0 1 0 11Z"/>',
    close: '<path d="m6 6 12 12M6 18 18 6"/>',
    expand: '<path d="M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5"/>',
    more: '<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>',
    send: '<path d="m22 2-7 20-4-9L2 9 22 2ZM11 13l6-6"/>',
    search: '<circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>',
    copy: '<rect x="8" y="8" width="12" height="13" rx="2"/><path d="M16 8V3H3v13h5"/>',
    disconnect: '<path d="m3 3 18 18M8 8l-4 4a4 4 0 0 0 6 6l2-2m1-8 2-2a4 4 0 0 1 6 6l-2 2M7 2v3M2 7h3m14 0 3-3"/>',
    stop: '<rect x="6" y="6" width="12" height="12" rx="2"/>',
    scan: '<path d="M8 3H3v5m13-5h5v5M3 16v5h5m13-5v5h-5M3 12h18"/>',
    bolt: '<path d="m13 2-9 12h7l-1 8 10-13h-7l1-7Z"/>',
    eye: '<path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/>',
  };
  const icon = (name) => `<svg viewBox="0 0 24 24" aria-hidden="true">${paths[name] || paths.terminal}</svg>`;
  const esc = (text) => String(text).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const btn = (text, action, ico = '', cls = '', extra = '') => `<button class="btn ${cls}" data-action="${action}" ${extra}>${ico ? icon(ico) : ''}${text}</button>`;
  const ib = (name, action, label, extra = '') => `<button class="icon-btn" data-action="${action}" aria-label="${label}" title="${label}" ${extra}>${icon(name)}</button>`;
  const brand = () => `<a class="brand" href="#home" aria-label="Code Link 首页"><span class="brand-mark">${icon('link')}</span><span>Code Link</span></a>`;
  const initial = () => ({
    role: new URLSearchParams(location.search).get('view') === 'mobile' || window.innerWidth <= 760 ? 'mobile' : 'desktop',
    page: 'home', peer: 'phone', connected: false, connecting: false, detail: false, selected: 'codex', filter: 'all', alert: 0,
    transport: 'remote', modal: null, fullscreen: false, draft: '', sync: true, readOnly: false, search: '',
    settings: { notifications: true, background: true, awake: false, remote: true, usb: true, bluetooth: false, lan: false },
    devices: [
      { id:'phone', name:'PGFM10', type:'phone', desc:'Android · 你的手机', available:true, online:false, mapped:true, taskIds:['codex','build','docs','shell'], control:true, via:'远程直连' },
      { id:'tablet', name:'Xiaomi Pad 6', type:'tablet', desc:'Android · 你的平板', available:false, online:false, mapped:false, taskIds:[], control:false, via:'局域网' },
    ],
    tasks: [
      {id:'codex', name:'Codex · 界面重构', group:'A', status:'waiting', path:'D:\\web\\my_pro\\code_LINK', meta:'等待确认命令', command:'npm run build', lines:[], draft:''},
      {id:'build', name:'Windows · 发布构建', group:'B', status:'running', path:'CodeLink.Desktop', meta:'正在生成安装包', lines:[], draft:''},
      {id:'docs', name:'文档链接检查', group:'B', status:'done', path:'scripts/check-docs.py', meta:'48 个链接检查通过', lines:[], draft:''},
      {id:'shell', name:'Codex · 验证计划', group:'A', status:'idle', path:'D:\\web\\my_pro\\code_LINK', meta:'选择检查范围', question:true, lines:[], draft:''},
    ],
  });
  let state = initial();
  let previousFocus = null, toastTimer, connectTimer;
  const mobile = () => state.role === 'mobile';
  const task = () => state.tasks.find(t => t.id === state.selected);
  const statusText = t => ({waiting:'等待授权',running:'运行中',done:'已完成',idle:'待输入',stopped:'已中断'})[t.status];
  const notices = [
    {title:'Codex 需要你的确认', sub:'npm run build · 允许后继续执行', icon:'shield', task:'codex', category:'等待授权'},
    {title:'文档链接检查已完成', sub:'48 个链接全部通过', icon:'check', task:'docs', category:'任务完成'},
    {title:'B 组进度已更新', sub:'1 / 2 已完成 · Windows 构建仍在运行', icon:'terminal', task:'build', category:'批次进度'},
  ];
  function toast(text) {
    const el = document.querySelector('#toast');
    el.textContent = text; el.className = 'toast-show';
    clearTimeout(toastTimer); toastTimer = setTimeout(() => { el.textContent = ''; el.className = ''; }, 3200);
  }
  function navigate(page, detail = false) {
    closeModal(); state.fullscreen = false; state.page = page; state.detail = detail;
    history.replaceState(null, '', `${location.pathname}${location.search}#${page}`);
    render(); window.scrollTo({top:0, behavior:'instant'});
  }
  function home() {
    const selected = state.devices.find(d => d.id === state.peer) || state.devices[0];
    const n = notices[state.alert];
    return `<header class="home-header">${brand()}<div class="home-links"><span class="host-available"><span class="status-dot"></span>${mobile() ? '电脑可连接' : '本机服务已就绪'}</span><button class="pill" data-action="workspace">工作台 ${icon('arrow')}</button></div></header>
    <main class="home-grid">
      <section class="art-panel art-${artwork}" aria-label="实时提醒预览" data-artwork="${artwork}">
        ${artwork === 'painting'
          ? '<img class="hero-artwork" src="../../assets/source/home-painting.png" alt="奶龙古典绘画" decoding="sync" fetchpriority="high">'
          : '<picture class="hero-gif"><source media="(prefers-reduced-motion: reduce)" srcset="assets/startup-still.png"><img class="hero-artwork" src="../../assets/startup.gif" alt="奶龙动态插画" decoding="sync" fetchpriority="high"></picture>'}
        <div class="alert-dock">
        <div class="live-card"><div class="live-card-head"><span class="live-indicator"></span>REAL-TIME ALERTS<time>刚刚</time></div>
          <div class="live-card-content"><span class="notice-square">${icon(n.icon)}</span><div><h3>${n.title}</h3><p>${n.sub}</p></div><button class="notice-arrow" data-action="open-alert" aria-label="查看${n.title}">${icon('arrow')}</button></div>
          <div class="live-card-progress">${notices.map((_,i) => `<span class="${i===state.alert?'on':''}"></span>`).join('')}</div>
        </div>
        <div class="alert-controls" aria-label="切换提醒示例">${notices.map((n,i)=>`<button data-action="alert" data-index="${i}" aria-label="${n.category}" aria-pressed="${i===state.alert}" class="${i===state.alert?'active':''}">${i+1}</button>`).join('')}</div>
        </div>
      </section>
      <section class="home-content"><div class="welcome"><h2>${mobile()?'连接电脑':'连接设备'}</h2></div>
        <div class="section-label"><span>最近连接</span><button data-action="refresh-peers">${icon('refresh')} 刷新</button></div>
        <div class="peer-list" role="group" aria-label="选择最近连接的设备">${mobile() ? `
          <button class="peer-card selected" data-action="select-peer" data-id="phone" aria-pressed="true"><span class="device-icon">${icon('monitor')}</span><span class="peer-info"><strong>ZARADEE-PC</strong><small>Windows · 上次连接于今天</small></span><span class="peer-right"><span class="status-dot"></span>可连接<span class="radio"></span></span></button>
          ` : state.devices.map(d=>`<button class="peer-card ${state.peer===d.id?'selected':''}" data-action="select-peer" data-id="${d.id}" aria-pressed="${state.peer===d.id}"><span class="device-icon">${icon(d.type)}</span><span class="peer-info"><strong>${esc(d.name)}</strong><small>${d.desc}</small></span><span class="peer-right">${d.available?'<span class="status-dot"></span>可连接':'离线'}<span class="radio"></span></span></button>`).join('')}
        </div>
        <button class="btn primary full connect-main ${state.connecting?'busy':''}" data-action="${!selected&&!mobile()?'pair':'connect'}" ${state.connecting?'disabled':''}><span class="left">${icon(state.connecting?'refresh':'link')} ${state.connecting?'正在连接…':mobile()?'连接 ZARADEE-PC':!selected?'连接新设备':selected.available?'连接 '+esc(selected.name):'查看连接方式'}</span>${icon('arrow')}</button>
        <div class="connection-caption">${icon('shield')} ${selected?'已保存配对':'首次配对'} · ${mobile()?'自动选择可用线路':esc(selected?.via||'选择连接方式')}</div>
        <div class="separator">首次使用</div><button class="new-pair" data-action="pair">${icon(mobile()?'scan':'plus')} ${mobile()?'扫码连接新电脑':'添加新设备'}</button>
        <div class="home-foot"><span class="tiny-key">A</span>单项提醒<span class="foot-divider"></span><span class="tiny-key">B</span>整组完成提醒</div>
      </section>
    </main>`;
  }
  const navItems = [['workspace','grid','工作台'],['devices','phone','设备'],['activity','bell','消息'],['settings','settings','设置']];
  function shell() {
    return `<div class="shell ${state.detail?'show-detail':''}"><aside class="sidebar">${brand()}<div><div class="nav-label">WORKSPACE</div><nav class="nav-group">${navItems.map(([p,i,label])=>`<button class="nav-item ${state.page===p?'active':''}" data-page="${p}">${icon(i)}${label}${p==='activity'&&taskWaiting()?'<span class="count">'+pendingCount()+'</span>':''}</button>`).join('')}<button class="nav-item return-home" data-page="home">${icon('back')}返回首页</button></nav></div><div class="sidebar-bottom"><div class="host-line"><span class="status-dot"></span>ZARADEE-PC</div><div>Windows 11 · 本机服务已就绪</div><div class="side-user"><img class="avatar" src="../../assets/source/home-painting.png" alt="">我的工作空间<span>LOCAL</span></div></div></aside>
    <div class="work-area"><header class="work-header"><div class="breadcrumb"><span>我的工作空间</span><span>/</span><b>${navItems.find(n=>n[0]===state.page)?.[2]||'工作台'}</b></div><div class="header-actions"><button class="connected ${state.connected?'':'disconnected'}" data-action="${state.connected?'connection-info':'connect'}">${state.connected?'<span class="status-dot"></span>':'↗ '}${state.connected?'远程直连':mobile()?'连接电脑':'连接设备'}</button><button class="icon-btn" data-page="activity" aria-label="消息">${icon('bell')}${taskWaiting()?'<span class="unread"></span>':''}</button><button class="icon-btn" data-page="home" aria-label="首页">${icon('grid')}</button></div></header>
    <main class="work-content">${state.page==='workspace'?workspace():state.page==='devices'?devicesPage():state.page==='activity'?activityPage():settingsPage()}</main></div>
    <nav class="mobile-nav" aria-label="主导航">${navItems.map(([p,i,label])=>`<button class="${state.page===p?'active':''}" data-page="${p}">${icon(i)}<span>${label}</span>${p==='activity'&&taskWaiting()?'<i></i>':''}</button>`).join('')}</nav></div>`;
  }
  function taskWaiting() { return state.tasks.some(t=>t.status==='waiting'); }
  function pendingCount() { return state.tasks.filter(t=>t.status==='waiting'||t.question).length; }
  function pageTitle(title, subtitle, action = '') { return `<div class="page-title"><div><h1>${title}</h1>${subtitle?`<p>${subtitle}</p>`:''}</div><div class="title-actions">${action}</div></div>`; }
  function workspace() {
    const waiting = pendingCount();
    const running = state.tasks.filter(t=>t.status==='running').length;
    const title = pageTitle('工作台','ZARADEE-PC · 4 个终端', btn(mobile()?'':'刷新终端','scan','refresh') + (mobile()?'':btn('映射终端','map','plus','primary')));
    return `${title}<div class="summary-row">
      <button class="summary-card amber" data-action="focus-waiting"><div><h3>待处理</h3><strong>${String(waiting).padStart(2,'0')}</strong></div><span>${icon('shield')}</span></button>
      <button class="summary-card" data-action="show-running"><div><h3>运行中</h3><strong>${String(running).padStart(2,'0')}</strong></div><span>${icon('terminal')}</span></button>
      <button class="summary-card" data-action="filter" data-filter="B"><div><h3>B 组进度</h3><strong>${state.tasks.filter(t=>t.group==='B'&&t.status==='done').length}<small> / ${state.tasks.filter(t=>t.group==='B').length}</small></strong></div><span>${icon('check')}</span></button>
    </div><div class="workspace-grid"><section class="session-panel"><div class="panel-heading">我的终端 <small>4 SESSIONS</small></div>
      <div class="filter-tabs" aria-label="终端分组">${[['all','全部'],['A','A · 单项'],['B','B · 整组']].map(([f,l])=>`<button data-action="filter" data-filter="${f}" class="${state.filter===f?'active':''}" aria-pressed="${state.filter===f}">${l}</button>`).join('')}</div>
      <div class="session-list">${sessionList()}</div>${batchMini()}
    </section><section class="terminal-panel">${terminal()}</section></div>
    <section class="devices-strip"><div class="section-title"><h2>${mobile()?'当前连接':'已配对设备'}</h2><button data-page="devices">管理设备 ${icon('arrow')}</button></div><div class="device-tiles">${mobile()?`<div class="device-tile"><span class="device-icon">${icon('monitor')}</span><div><strong>ZARADEE-PC</strong><p><span class="status-dot"></span>远程直连 · 已连接</p></div><button data-action="connection-info">详情</button></div>`:state.devices.map(d=>`<div class="device-tile"><span class="device-icon">${icon(d.type)}</span><div><strong>${esc(d.name)}</strong><p>${d.online?'<span class="status-dot"></span>已连接':d.available?'可连接 · '+d.via:'上次连接于昨天'}</p></div><button data-action="${d.online?'map':'reconnect-device'}" data-id="${d.id}">${d.online?'管理映射':'重连'}</button></div>`).join('')+`<button class="device-tile add-device" data-action="pair">${icon('plus')} 添加设备</button>`}</div></section>`;
  }
  function sessionList() {
    const filtered = state.tasks.filter(t=>(state.filter==='all'||t.group===state.filter) && (!state.search||t.name.toLowerCase().includes(state.search.toLowerCase())));
    return filtered.length ? filtered.map(t=>`<button class="session-card ${state.selected===t.id?'active':''} ${t.status==='waiting'?'waiting':''}" data-action="select-task" data-id="${t.id}"><span class="session-icon">${icon(t.status==='waiting'?'shield':t.status==='done'?'check':'terminal')}</span><span><strong>${esc(t.name)}</strong><small>${esc(t.path)}</small><span class="state ${t.status==='waiting'?'wait':t.status==='done'?'success':''}"><i class="state-dot"></i>${statusText(t)}<span class="session-meta"> · ${esc(t.meta)}</span></span></span><span class="group-tag">${t.group}</span><span class="session-chevron">${icon('arrow')}</span></button>`).join('') : '<div class="empty-state">这个分组还没有终端。</div>';
  }
  function batchMini() {
    const all=state.tasks.filter(t=>t.group==='B'), done=all.filter(t=>t.status==='done').length;
    return `<div class="batch-mini"><div class="top"><span>B 组 · 发布准备</span><span>${done} / ${all.length}</span></div><div class="progress-track"><span style="width:${all.length?done/all.length*100:0}%"></span></div><small>${done===all.length?'整组已完成':'全部完成时提醒'}</small></div>`;
  }
  function terminal(isFull = false) {
    const t=task(), waiting=t.status==='waiting';
    return `<div class="terminal-toolbar"><div class="terminal-name"><button class="mobile-back" data-action="task-back" aria-label="返回终端列表">${icon('back')}</button><div><h2>${esc(t.name)} <span class="badge ${waiting?'amber':''}">${statusText(t)}</span></h2><p>${esc(t.path)}</p></div></div><div class="terminal-tools">${!mobile()?`<button data-action="map">${icon('phone')}映射</button>`:''}<button data-action="task-options" aria-label="终端设置" title="终端设置">${icon('more')}</button><button data-action="${isFull?'exit-fullscreen':'fullscreen'}" aria-label="${isFull?'退出全屏':'全屏终端'}" title="${isFull?'退出全屏':'全屏终端'}">${icon(isFull?'close':'expand')}</button></div></div>
      <div class="terminal-window" role="log" aria-label="终端输出" tabindex="0">${terminalLines(t)}${t.lines.map(l=>`<pre class="${l.kind||''}">${esc(l.text)}</pre>`).join('')}<span class="cursor"></span></div>
      <div class="terminal-footer"><span class="output-status">${state.connected?'<span class="status-dot"></span>实时输出':'上次同步'}</span><button data-action="scroll-sync">${icon(state.sync?'link':'eye')} ${state.sync?'跟随电脑滚动':'本地浏览'}</button><button class="right" data-action="latest">最新输出 ${icon('down')}</button></div>
      ${waiting?`<div class="approval"><div class="approval-head">${icon('shield')}需要你的确认</div><code>${esc(t.command)}</code><div class="approval-actions">${btn('允许一次','approve','check','primary',!state.connected||state.readOnly?'disabled':'')}${btn('拒绝','reject','','',!state.connected||state.readOnly?'disabled':'')}${btn('取消任务','cancel-task','','',!state.connected||state.readOnly?'disabled':'')}</div>${!state.connected?'<button class="reconnect-inline" data-action="connect">连接后处理请求 →</button>':state.readOnly?'<span class="readonly-caption">当前为只读模式</span>':''}</div>`:''}
      ${t.question?`<form class="question-card"><h3>${icon('terminal')}这次检查哪些界面？</h3>${['桌面端与手机端','仅桌面端','仅手机端'].map((v,i)=>`<label><input name="scope" type="radio" value="${v}" ${i===0?'checked':''} ${!state.connected||state.readOnly?'disabled':''}>${v}</label>`).join('')}<button class="btn primary" type="submit" ${!state.connected||state.readOnly?'disabled':''}>提交选择 ${icon('arrow')}</button></form>`:''}
      ${mobile()?`<div class="input-permission"><span>${icon(state.readOnly?'eye':'shield')} ${state.readOnly?'只读模式':'已获得控制权限'}</span><button data-action="readonly">${state.readOnly?'请求控制':'切为只读'}</button></div><div class="key-strip">${['Esc','Tab','↑','↓','←','→','Ctrl+C','Enter'].map(k=>`<button data-action="key" data-key="${k}" ${state.readOnly||!state.connected?'disabled':''}>${k}</button>`).join('')}</div><form class="composer"><textarea id="terminal-draft" aria-label="发送到电脑终端" placeholder="${state.readOnly?'当前为只读模式':'发送到电脑终端…'}" rows="1" ${state.readOnly||!state.connected?'disabled':''}>${esc(t.draft)}</textarea><button class="btn primary" type="submit" aria-label="发送" ${state.readOnly||!state.connected?'disabled':''}>${icon('send')}</button></form>`:`<div class="desktop-terminal-action"><span>${icon('monitor')}输入与操作在电脑原终端中进行</span><button data-action="open-native">前往原终端 ${icon('arrow')}</button></div>`}`;
  }
  function terminalLines(t) {
    const lines={
      codex:`<pre class="log-muted">╭─ Codex / code_LINK ─────────────────────╮</pre><pre class="prompt">› 检查界面改动并验证构建</pre><pre>\n• 已更新工作台布局与设备连接入口</pre><pre>• 正在检查桌面与移动端的交互</pre><pre class="log-green">\n✓ 资源检查通过</pre><pre class="log-green">✓ 类型检查通过</pre><pre class="log-muted">\n─────────────────────────────────────────</pre><pre class="log-amber">${t.status==='waiting'?'? 请求运行 npm run build':t.status==='stopped'?'× 命令未执行':'› 已获得授权，正在执行构建'}</pre>`,
      build:`<pre class="prompt">PS &gt; dotnet publish CodeLink.Desktop</pre><pre class="log-muted">\n  正在确定要还原的项目…</pre><pre>  所有项目均为最新，无需还原。</pre><pre class="log-green">\n✓ CodeLink.Core → bin/Release/net8.0</pre><pre class="log-green">✓ CodeLink.Desktop → bin/Release</pre><pre>\n  正在生成 Windows 发布包…</pre><pre class="log-muted">  [████████████████░░░░░░░░] 68%</pre>`,
      docs:`<pre class="prompt">PS &gt; python scripts/check-docs.py</pre><pre>\nChecking documentation links…</pre><pre class="log-green">\n✓ README.md\n✓ README.zh-CN.md\n✓ docs/INSTALL.md\n✓ docs/REMOTE.md</pre><pre class="log-green">\n48 links checked · 0 broken links</pre><pre class="log-muted">\nProcess finished with exit code 0</pre>`,
      shell:`<pre class="log-muted">Codex / code_LINK</pre><pre class="prompt">\n› 制定本次回归检查计划</pre><pre>\n已整理终端、设备连接与授权流程。</pre><pre class="log-amber">\n? ${t.question?'请选择本次检查的界面范围':'已收到检查范围，继续执行'}</pre>`,
    };
    return lines[t.id] || lines.shell;
  }
  function devicesPage() {
    return `${pageTitle('设备','',btn(mobile()?'连接电脑':'添加设备','pair','plus','primary'))}<div class="device-management">${mobile()?deviceCard({id:'pc',name:'ZARADEE-PC',type:'monitor',online:state.connected,via:'远程直连',mapped:true,control:!state.readOnly,available:true}):state.devices.map(deviceCard).join('')}</div>`;
  }
  function deviceCard(d) {
    return `<section class="manage-card"><div class="manage-card-head"><span class="device-icon">${icon(d.type)}</span><div><h2>${esc(d.name)}</h2><p>${d.online?'<span class="status-dot"></span>已连接 · '+d.via:d.available?'可连接 · 已保存配对':'离线 · 上次连接于昨天'}</p></div><span class="device-online-marker ${d.online?'on':''}"></span></div><div class="manage-details"><div><b>${d.online?d.via:'自动'}</b>连接方式</div><div><b>${d.mapped?(d.taskIds?.length||4)+' 个终端':'未映射'}</b>终端访问</div><div><b>${d.control?'可控制':'只读'}</b>操作权限</div></div><div class="manage-actions">${d.online?btn('管理映射','map','terminal','',`data-id="${d.id}"`)+btn('断开','disconnect','disconnect','',`data-id="${d.id}"`):btn('快速重连','reconnect-device','link','primary',`data-id="${d.id}"`)}${btn(mobile()?'详情':'更多',mobile()?'connection-info':'device-options','more','',`data-id="${d.id}"`)}</div></section>`;
  }
  function activityPage() {
    return `${pageTitle('消息','',btn('通知偏好','notification-settings','settings'))}<div class="activity-list">${notices.map((n,i)=>`<article class="activity-row"><span class="notice-square ${i===0?'amber':''}">${icon(n.icon)}</span><div><h3>${n.title}${i===0&&!taskWaiting()?'<span class="badge">已处理</span>':''}</h3><p>${n.sub}</p><button data-action="notice-task" data-id="${n.task}">${i===0&&taskWaiting()?'处理请求':'查看终端'} ${icon('arrow')}</button></div><time>${i===0?'刚刚':i===1?'2 分钟前':'5 分钟前'}</time></article>`).join('')}</div>`;
  }
  function settingsPage() {
    const row=(key,title,desc)=>`<div class="setting-row"><div><h3>${title}</h3><p>${desc}</p></div><button class="switch ${state.settings[key]?'on':''}" data-action="toggle-setting" data-key="${key}" role="switch" aria-checked="${state.settings[key]}" aria-label="${title}"></button></div>`;
    return `${pageTitle('设置','')}<div class="settings-sections"><section class="settings-card"><h2>提醒</h2>${row('notifications','任务通知','A 组逐项提醒，B 组全部完成后提醒')}${row('background','后台保持连接','切换应用后继续接收进度与授权请求')}${row('awake','终端常亮','查看终端时保持屏幕开启')}</section><section class="settings-card"><h2>连接方式</h2>${row('remote','远程连接','自动选择直连或中继')}${row('usb','USB','通过数据线连接电脑')}${row('bluetooth','蓝牙','附近设备直连')}${row('lan','局域网','在同一网络中连接')}</section><section class="settings-card"><h2>工作空间</h2><div class="setting-row"><div><h3>默认提醒分组</h3><p>新映射终端的初始分组</p></div><select aria-label="默认提醒分组" id="default-group"><option>B · 整组完成</option><option>A · 单项提醒</option></select></div></section></div>`;
  }
  function render() {
    app.classList.toggle('is-mobile',mobile());
    app.classList.toggle('home-screen',state.page==='home');
    document.body.classList.toggle('mobile-preview',mobile());
    document.querySelectorAll('[data-role]').forEach(b=>{b.classList.toggle('active',b.dataset.role===state.role);b.setAttribute('aria-pressed',b.dataset.role===state.role);});
    app.innerHTML = state.page==='home'?home():shell();
    if(state.fullscreen) renderFullscreen();
  }
  function renderFullscreen() {
    const old=document.querySelector('.fullscreen-terminal'); if(old) old.remove();
    const el=document.createElement('section'); el.className='fullscreen-terminal'; el.setAttribute('aria-label','全屏终端'); el.innerHTML=terminal(true); app.append(el);
  }
  function openModal(type, id) {
    previousFocus=document.activeElement; state.modal={type,id}; renderModal();
  }
  function closeModal() {
    state.modal=null; overlay.innerHTML=''; app.inert=false;
    if(previousFocus?.isConnected) previousFocus.focus(); previousFocus=null;
  }
  function renderModal() {
    if(!state.modal) return;
    const {type,id}=state.modal;
    const t=task(), d=id==='pc'?{...state.devices[0],id:'pc',name:'ZARADEE-PC',control:!state.readOnly}:state.devices.find(d=>d.id===id)||state.devices[0]||{id:'new',name:'新设备',mapped:false,control:false};
    let title='', sub='', content='', footer='';
    if(type==='pair') {
      title=mobile()?'连接新电脑':'添加新设备'; sub=mobile()?'选择一种连接方式':'在手机打开 Code Link，扫描配对码';
      content=`<div class="transport-tabs">${[['remote','远程'],['usb','USB'],['bluetooth','蓝牙'],['lan','局域网']].map(([v,l])=>`<button data-action="transport" data-value="${v}" class="${state.transport===v?'active':''}">${l}</button>`).join('')}</div>`;
      const explain={remote:mobile()?'扫描电脑端配对码，或粘贴邀请链接。':'配对后自动选择直连或中继，手机与电脑无需处于同一网络。',usb:'使用数据线连接电脑，开启手机的 USB 调试后选择设备。',bluetooth:'开启双方蓝牙，选择附近的设备完成配对。',lan:'手机与电脑连接同一网络，输入电脑显示的地址。'};
      content+=`<div class="transport-explain">${icon({remote:'cloud',usb:'link',bluetooth:'wifi',lan:'wifi'}[state.transport])}<span>${explain[state.transport]}</span></div>`;
      if(state.transport==='remote') content+=mobile()?`<button class="scan-preview" data-action="pair-done">${icon('scan')}<span>扫描电脑配对码</span><small>点击预览配对成功状态</small></button><label for="invite">邀请链接</label><input class="field" id="invite" placeholder="粘贴电脑端邀请链接">`:`<div class="pair-illustration">${icon('scan')}<span>配对码显示区域</span><small>布局预览</small></div><div class="pair-meta">ZARADEE-PC · 有效期 10 分钟</div><button class="btn full" data-action="copy-invite">${icon('copy')}复制邀请链接示例</button>`;
      if(state.transport==='usb'||state.transport==='bluetooth') content+=`<button class="peer-card selected" style="margin-top:18px" data-action="select-discovered"><span class="device-icon">${icon(mobile()?'monitor':'phone')}</span><span class="peer-info"><strong>${mobile()?'ZARADEE-PC':'PGFM10'}</strong><small>已发现 · ${state.transport==='usb'?'USB':'蓝牙'}</small></span><span class="peer-right">${icon('check')}</span></button>`;
      if(state.transport==='lan') content+=`<label for="lan-address">电脑地址</label><input id="lan-address" class="field" placeholder="192.168.1.10:28465" value="192.168.1.10:28465">`;
      footer=btn('取消','close')+btn('预览配对成功','pair-done','link','primary');
    } else if(type==='map') {
      title=mobile()?'终端访问权限':'映射终端'; sub=mobile()?'ZARADEE-PC · 选择在手机显示的终端':'选择发送到 '+esc(d.name)+' 的终端';
      content=state.tasks.map(t=>`<div class="mapping-option"><input id="map-${t.id}" type="checkbox" value="${t.id}" ${d.taskIds?.includes(t.id)?'checked':''}><label for="map-${t.id}">${esc(t.name)}<small>${esc(t.path)}</small></label><span class="badge">${t.group} 组</span></div>`).join('')+`<div class="setting-row"><div><h3>允许移动端控制</h3><p>输入文本、按键与处理授权请求</p></div><button class="switch ${d.control?'on':''}" data-action="map-control" aria-label="允许移动端控制" role="switch" aria-checked="${d.control}"></button></div>`;
      footer=btn('取消','close')+btn('保存映射','save-map','check','primary',`data-id="${d.id}"`);
    } else if(type==='task-options') {
      title='终端设置'; sub=esc(t.path);
      content=`<label for="task-name">终端名称</label><input class="field" id="task-name" value="${esc(t.name)}"><label for="task-group">提醒分组</label><select class="field" id="task-group"><option value="A" ${t.group==='A'?'selected':''}>A · 每个任务完成时提醒</option><option value="B" ${t.group==='B'?'selected':''}>B · 整组完成时提醒</option></select><div class="terminal-option-actions">${btn('中断任务','interrupt','stop','danger')}${btn('取消待处理授权','cancel-approval','close','',taskWaiting()?'':'disabled')}</div>`;
      footer=btn('取消','close')+btn('保存','save-task','check','primary');
    } else if(type==='device-options') {
      title=esc(d.name); sub='已保存的配对';
      content=`<label for="device-name">设备名称</label><input class="field" id="device-name" value="${esc(d.name)}"><div class="terminal-option-actions">${btn('移除配对','forget-confirm','disconnect','danger',`data-id="${d.id}"`)}</div>`;
      footer=btn('取消','close')+btn('保存','save-device','check','primary',`data-id="${d.id}"`);
    } else if(type==='forget-confirm') {
      title='移除这个配对？'; sub=esc(d.name); content='<p class="modal-body-text">移除后，再次连接需要重新配对。</p>'; footer=btn('保留配对','close')+btn('移除','forget','disconnect','danger',`data-id="${d.id}"`);
    } else if(type==='offline') {
      title='设备暂时离线'; sub=esc(d.name); content='<div class="offline-illustration">'+icon('phone')+'</div><p class="modal-body-text">在设备上打开 Code Link，即可再次连接。</p>';footer=btn('关闭','close')+btn('切换连接方式','pair','link','primary');
    } else if(type==='connection-info') {
      title='连接详情'; sub='ZARADEE-PC ↔ PGFM10'; content='<div class="connection-path"><span>'+icon('monitor')+'电脑</span><i></i><b>远程直连</b><i></i><span>'+icon('phone')+'手机</span></div><div class="manage-details"><div><b>已配对</b>设备身份</div><div><b>iroh</b>连接通道</div><div><b>4 个</b>映射终端</div></div>'; footer=btn('完成','close','','primary');
    }
    overlay.innerHTML=`<div class="overlay-backdrop"><section class="modal" role="dialog" aria-modal="true" aria-labelledby="dialog-title"><div class="modal-header"><h2 id="dialog-title">${title}</h2>${ib('close','close','关闭弹窗')}</div><p class="sub">${sub}</p>${content}<div class="modal-footer">${footer}</div></section></div>`;
    app.inert=true;
    requestAnimationFrame(()=>overlay.querySelector('button,input,select')?.focus());
  }
  function connect() {
    const d=state.devices.find(d=>d.id===state.peer)||state.devices[0];
    if(!d&&!mobile()){openModal('pair');return;}
    if(!mobile()&&!d.available) {openModal('offline',d.id);return;}
    state.connecting=true; render();
    clearTimeout(connectTimer);
    connectTimer=setTimeout(()=>{state.connecting=false;state.connected=true;if(d)d.online=true;navigate('workspace');toast('演示连接已建立');},750);
  }
  function decide(approved) {
    const t=task(); if(t.status!=='waiting') return;
    t.status=approved?'running':'stopped';t.meta=approved?'正在执行构建':'授权已拒绝';
    t.lines.push({kind:approved?'log-green':'log-amber',text:approved?'✓ 允许一次，开始运行 npm run build':'× 已拒绝，命令未执行'});
    render();toast(approved?'已允许本次命令':'已拒绝本次命令');
  }
  function send(text) {
    if(state.readOnly||!state.connected) {toast('请先连接并获得控制权限');return;}
    if(!text.trim()) return;
    task().lines.push({kind:'prompt',text:'› '+text});task().draft='';render();
    document.querySelector('.fullscreen-terminal .terminal-window, .terminal-panel .terminal-window')?.scrollTo({top:99999});
    toast('演示输入已发送');
  }
  document.addEventListener('click', e=>{
    const b=e.target.closest('button,[data-page]');
    if(!b||b.disabled) return;
    const a=b.dataset.action, id=b.dataset.id;
    if(b.dataset.role) {
      state.role=b.dataset.role;state.detail=false;state.fullscreen=false;closeModal();render();return;
    }
    if(b.dataset.page) {navigate(b.dataset.page);return;}
    switch(a) {
      case 'reset': clearTimeout(connectTimer); {const role=state.role;state=initial();state.role=role;closeModal();navigate('home');toast('已恢复演示初始状态');} break;
      case 'select-peer': state.peer=id;render();break;
      case 'connect':connect();break;
      case 'workspace':navigate('workspace');break;
      case 'refresh-peers':toast('已刷新：1 台设备可连接');break;
      case 'alert':state.alert=Number(b.dataset.index);render();break;
      case 'open-alert':state.selected=notices[state.alert].task;navigate('workspace',true);break;
      case 'select-task':state.selected=id;state.detail=true;render();window.scrollTo(0,0);break;
      case 'task-back':state.detail=false;render();break;
      case 'filter':state.filter=b.dataset.filter;if(state.filter!=='all'&&task().group!==state.filter){const first=state.tasks.find(t=>t.group===state.filter);if(first)state.selected=first.id;}state.detail=false;render();break;
      case 'focus-waiting': {const t=state.tasks.find(t=>t.status==='waiting'||t.question);if(t){state.selected=t.id;state.detail=true;state.filter='all';render();}else toast('所有请求都已处理');break;}
      case 'show-running': {const t=state.tasks.find(t=>t.status==='running');if(t){state.selected=t.id;state.detail=true;state.filter='all';render();}else toast('暂时没有运行中的任务');break;}
      case 'scan':toast('演示终端列表已刷新 · 4 个窗口');break;
      case 'approve':decide(true);break;
      case 'reject':decide(false);break;
      case 'cancel-task':task().status='stopped';task().meta='任务已取消';render();toast('演示任务已取消');break;
      case 'map':openModal('map',id);break;
      case 'pair':openModal('pair');break;
      case 'transport':state.transport=b.dataset.value;renderModal();break;
      case 'select-discovered':toast('已选择发现的演示设备');break;
      case 'pair-done':state.connected=true;if(!state.devices.length)state.devices.push(initial().devices[0]);state.devices[0].online=true;state.devices[0].available=true;closeModal();navigate('devices');toast('演示配对成功，已保存此设备');break;
      case 'copy-invite':{const text='codelink://preview/invite-example';navigator.clipboard?.writeText(text).then(()=>toast('已复制邀请链接示例')).catch(()=>toast(text));if(!navigator.clipboard)toast(text);break;}
      case 'map-control':b.classList.toggle('on');b.setAttribute('aria-checked',b.classList.contains('on'));break;
      case 'save-map': {const d=state.devices.find(d=>d.id===id)||state.devices[0];const checked=[...overlay.querySelectorAll('.mapping-option input:checked')];const n=checked.length;if(d){d.mapped=n>0;d.taskIds=checked.map(i=>i.value);d.control=overlay.querySelector('[data-action="map-control"]').classList.contains('on');if(mobile())state.readOnly=!d.control;}closeModal();render();toast(`已保存映射 · ${n} 个终端`);break;}
      case 'task-options':openModal('task-options');break;
      case 'save-task':task().name=overlay.querySelector('#task-name').value.trim()||task().name;task().group=overlay.querySelector('#task-group').value;closeModal();render();toast('终端设置已保存');break;
      case 'interrupt':task().status='stopped';task().meta='任务已中断';task().lines.push({kind:'log-amber',text:'^C · 任务已中断'});closeModal();render();toast('演示任务已中断');break;
      case 'cancel-approval':{const t=state.tasks.find(t=>t.status==='waiting');if(t){t.status='stopped';t.meta='授权请求已取消';}closeModal();render();toast('待处理授权已取消');break;}
      case 'fullscreen':state.fullscreen=true;renderFullscreen();break;
      case 'exit-fullscreen':state.fullscreen=false;document.querySelector('.fullscreen-terminal')?.remove();break;
      case 'scroll-sync':state.sync=!state.sync;render();break;
      case 'latest':document.querySelectorAll('.terminal-window').forEach(el=>el.scrollTo({top:el.scrollHeight,behavior:'smooth'}));toast('已回到最新输出');break;
      case 'readonly':state.readOnly=!state.readOnly;render();toast(state.readOnly?'已切换为只读':'演示控制权限已授予');break;
      case 'key':if(b.dataset.key==='Ctrl+C'){task().status='stopped';task().meta='已发送 Ctrl+C';task().lines.push({kind:'log-amber',text:'^C'});render();}else if(b.dataset.key==='Enter'&&task().draft.trim())send(task().draft);else toast('演示按键：'+b.dataset.key);break;
      case 'open-native':toast('正式版本将在电脑上聚焦对应的原终端窗口');break;
      case 'reconnect-device':if(id==='pc'){state.connected=true;render();toast('演示电脑连接已恢复');}else {const d=state.devices.find(d=>d.id===id);if(!d.available)openModal('offline',id);else {d.online=true;state.connected=true;render();toast('演示设备已重连');}}break;
      case 'disconnect':if(id==='pc')state.connected=false;else {state.devices.find(d=>d.id===id).online=false;state.connected=state.devices.some(d=>d.online);}render();toast('演示连接已断开');break;
      case 'device-options':openModal('device-options',id);break;
      case 'save-device':{const d=state.devices.find(d=>d.id===id);if(d)d.name=overlay.querySelector('#device-name').value.trim()||d.name;closeModal();render();toast('设备名称已保存');break;}
      case 'forget-confirm':openModal('forget-confirm',id);break;
      case 'forget':state.devices=state.devices.filter(d=>d.id!==id);state.peer=state.devices[0]?.id;state.connected=state.devices.some(d=>d.online);closeModal();render();toast('演示配对已移除');break;
      case 'notice-task':state.selected=id;state.filter='all';navigate('workspace',true);break;
      case 'toggle-setting':state.settings[b.dataset.key]=!state.settings[b.dataset.key];b.classList.toggle('on',state.settings[b.dataset.key]);b.setAttribute('aria-checked',state.settings[b.dataset.key]);break;
      case 'notification-settings':navigate('settings');break;
      case 'connection-info':openModal('connection-info');break;
      case 'close':closeModal();break;
    }
  });
  document.addEventListener('input',e=>{if(e.target.id==='terminal-draft')task().draft=e.target.value;});
  document.addEventListener('change',e=>{if(e.target.id==='default-group')toast('默认提醒分组已更新');});
  document.addEventListener('submit',e=>{if(e.target.matches('.composer')){e.preventDefault();send(e.target.querySelector('textarea').value);}if(e.target.matches('.question-card')){e.preventDefault();if(!state.connected||state.readOnly)return;task().question=false;task().status='running';task().meta='正在执行检查';task().lines.push({kind:'prompt',text:'› 检查范围：'+new FormData(e.target).get('scope')});render();toast('演示回答已提交');}});
  overlay.addEventListener('click',e=>{if(e.target.classList.contains('overlay-backdrop'))closeModal();});
  document.addEventListener('keydown',e=>{
    if(e.key==='Escape'){if(state.modal)closeModal();else if(state.fullscreen){state.fullscreen=false;document.querySelector('.fullscreen-terminal')?.remove();}}
    if(e.key==='Tab'&&state.modal){const list=[...overlay.querySelectorAll('button:not(:disabled),input,select,textarea')];const first=list[0],last=list.at(-1);if(e.shiftKey&&document.activeElement===first){e.preventDefault();last.focus();}else if(!e.shiftKey&&document.activeElement===last){e.preventDefault();first.focus();}}
  });
  window.addEventListener('hashchange',()=>{const p=location.hash.slice(1);if(['home','workspace','devices','activity','settings'].includes(p))navigate(p);});
  const start=location.hash.slice(1);if(['workspace','devices','activity','settings'].includes(start))state.page=start;
  render();
})();
