(function () {
  if (window.top !== window || window.__hhxDownloads) return;
  window.__hhxDownloads = true;
  let current, channel, offset = 0, pending = false;
  const chunkSize = 49152;

  // WebView cannot hand page-local blobs or data URLs to Android's download manager.
  function download(event) {
    const link = event.composedPath().find(node => node.tagName === 'A' && node.hasAttribute('download'));
    if (!link || !channel) return;
    const url = link.href;
    if (!url.startsWith('blob:' + location.origin + '/') && !/^data:image\/(png|jpeg|webp);base64,/i.test(url)) return;
    event.preventDefault();
    if (pending) return;
    pending = true;
    fetch(url).then(r => r.blob()).then(file => {
      current = file;
      offset = 0;
      channel.postMessage(JSON.stringify({name: link.download, type: file.type.split(';')[0], size: file.size}));
    }).catch(() => { pending = false; channel.postMessage('error'); });
  }

  function receive(event) {
    if (event.data !== 'hhx-file-output-v1' || !event.ports[0]) return;
    window.removeEventListener('message', receive);
    channel = event.ports[0];
    channel.onmessage = async e => {
      if (e.data !== 'read' || !current) {
        current = null;
        pending = false;
        return;
      }
      try {
        const bytes = new Uint8Array(await current.slice(offset, offset + chunkSize).arrayBuffer());
        offset += bytes.length;
        let str = '';
        for (let i = 0; i < bytes.length; i += 8192) str += String.fromCharCode.apply(null, bytes.subarray(i, i + 8192));
        channel.postMessage('chunk:' + btoa(str));
      } catch (_) { channel.postMessage('error'); }
    };
    window.addEventListener('click', download, true);
  }
  window.addEventListener('message', receive);
})();
