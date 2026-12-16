// "Messages | Notifications" tabs like the official app (the two are separate web pages).
if (boltv.page === 'inbox' || boltv.page === 'notifications') {
  var d = document, bar = d.getElementById('boltv-tabs'), content = d.getElementById('content');
  if (!bar && content && boltv.ready(content)) {
    bar = d.createElement('div');
    bar.id = 'boltv-tabs';
    bar.innerHTML = '<div class="boltv-tabs-title"></div><div class="boltv-tabs-row">'
      + '<a href="/inbox"></a><a href="/member/notifications"></a></div>';
    bar.firstChild.textContent = boltv.texts.inbox;
    bar.lastChild.children[0].textContent = boltv.texts.messages;
    bar.lastChild.children[1].textContent = boltv.texts.notifications;
    content.insertBefore(bar, content.firstChild);
  }
  if (bar) {
    bar.lastChild.children[0].classList.toggle('on', boltv.page === 'inbox');
    bar.lastChild.children[1].classList.toggle('on', boltv.page === 'notifications');
  }
}
