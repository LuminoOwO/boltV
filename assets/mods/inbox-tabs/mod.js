// "Messages | Notifications" tabs like the official app (the two are separate web pages).
if (vlite.page === 'inbox' || vlite.page === 'notifications') {
  var d = document, bar = d.getElementById('vlite-tabs'), content = d.getElementById('content');
  if (!bar && content) {
    bar = d.createElement('div');
    bar.id = 'vlite-tabs';
    bar.innerHTML = '<div class="vlite-tabs-title"></div><div class="vlite-tabs-row">'
      + '<a href="/inbox"></a><a href="/member/notifications"></a></div>';
    bar.firstChild.textContent = vlite.texts.inbox;
    bar.lastChild.children[0].textContent = vlite.texts.messages;
    bar.lastChild.children[1].textContent = vlite.texts.notifications;
    content.insertBefore(bar, content.firstChild);
  }
  if (bar) {
    bar.lastChild.children[0].classList.toggle('on', vlite.page === 'inbox');
    bar.lastChild.children[1].classList.toggle('on', vlite.page === 'notifications');
  }
}
