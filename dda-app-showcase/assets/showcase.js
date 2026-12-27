(function(){
  function initTabs(){
    document.querySelectorAll('.dda-showcase').forEach(function(root){
      const tabs = Array.from(root.querySelectorAll('.dda-tab[data-target]'));
      const panels = Array.from(root.querySelectorAll('.dda-panel[id]'));
      if(!tabs.length || !panels.length) return;
      function activate(targetId, push){
        tabs.forEach(function(t){
          const on = t.dataset.target === targetId;
          t.classList.toggle('is-active', on);
          t.setAttribute('aria-selected', on ? 'true' : 'false');
          t.tabIndex = on ? 0 : -1;
        });
        panels.forEach(function(p){
          const on = p.id === targetId;
          p.classList.toggle('is-active', on);
          p.hidden = !on;
        });
        if(push){
          const active = tabs.find(t=>t.dataset.target===targetId);
          if(active && active.dataset.slug){
            const url = new URL(window.location.href);
            url.searchParams.set('dda_app', active.dataset.slug);
            window.history.replaceState({}, '', url);
          }
        }
      }
      tabs.forEach(function(tab){
        tab.addEventListener('click', function(){ activate(tab.dataset.target, true); });
        tab.addEventListener('keydown', function(e){
          const idx = tabs.indexOf(tab);
          if(e.key==='ArrowRight' || e.key==='ArrowLeft'){
            e.preventDefault();
            const next = e.key==='ArrowRight' ? tabs[(idx+1)%tabs.length] : tabs[(idx-1+tabs.length)%tabs.length];
            next.focus(); activate(next.dataset.target, true);
          }
        });
      });
    });
  }
  function initLightbox(){
    const lb = document.getElementById('ddaLightbox');
    if(!lb) return;
    const img = lb.querySelector('img');
    const close = () => { lb.classList.remove('open'); img.src=''; };
    document.addEventListener('click', function(e){
      const shot = e.target.closest('.dda-shot');
      if(shot){
        e.preventDefault();
        img.src = shot.dataset.full || '';
        if(img.src) lb.classList.add('open');
        return;
      }
      if(e.target === lb || e.target.closest('.dda-lightbox-close')) close();
    });
    document.addEventListener('keydown', function(e){ if(e.key==='Escape') close(); });
  }
  function init(){ initTabs(); initLightbox(); }
  if(document.readyState==='loading') document.addEventListener('DOMContentLoaded', init); else init();
})();
