const status = document.getElementById('status');
const rooms = document.getElementById('rooms');
const source = new EventSource('/api/rooms/events');

source.addEventListener('rooms', event => {
    const snapshot = JSON.parse(event.data);
    const fragment = document.createDocumentFragment();
    for (const room of snapshot) {
        const item = document.createElement('li');
        const name = document.createElement('strong');
        const date = document.createElement('time');
        const id = document.createElement('small');
        // Treat all database content as text, including HTML-like room names.
        name.textContent = room.name;
        date.dateTime = room.createdAt;
        date.textContent = new Date(room.createdAt).toLocaleString('da-DK');
        id.textContent = room.id;
        item.append(name, date, id);
        fragment.append(item);
    }
    rooms.replaceChildren(fragment);
    document.getElementById('empty').hidden = snapshot.length > 0;
    document.getElementById('empty').textContent = 'Ingen chatrum endnu. Opret et rum i gRPC-klienten.';
    document.getElementById('count').textContent = `${snapshot.length} rum`;
    document.getElementById('updated').textContent = `Opdateret ${new Date().toLocaleTimeString('da-DK')}`;
    status.textContent = '● Live';
    status.dataset.connected = 'true';
});

source.onerror = () => {
    status.textContent = 'Forbindelsen er afbrudt. Prøver igen…';
    status.dataset.connected = 'false';
};
window.addEventListener('pagehide', () => source.close());
