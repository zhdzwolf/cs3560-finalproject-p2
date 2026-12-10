package org.example.quake;

final class ExplorerPage {
    private ExplorerPage() {}

    static final String HTML = """
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Earthquake Feed Explorer</title>
            <style>
            :root{font-family:system-ui;color:#172746;background:#edf2fa}
            body{max-width:70rem;margin:3rem auto;padding:0 1.25rem}
            h1{font-size:clamp(2rem,6vw,3.3rem);margin:0}
            h2{margin-top:0} header a{display:inline-block;margin-top:.6rem;color:#234f86}
            section{background:white;border:1px solid #ced8ed;border-radius:1rem;padding:1.25rem;margin:1rem 0}
            form,.controls,li{display:flex;flex-wrap:wrap;align-items:end;gap:.65rem}
            label{display:grid;gap:.25rem} button,select,input{font:inherit;padding:.4rem .6rem;border-radius:.35rem}
            select,input{border:1px solid #8292ae} button{background:#234f86;color:white;border:1px solid #234f86;cursor:pointer}
            button.secondary{background:white;color:#234f86}
            li{align-items:center;margin:.5rem 0} ul{list-style:none;padding:0}
            table{border-collapse:collapse;width:100%} td,th{text-align:left;padding:.65rem;border-bottom:1px solid #e0e7f4}
            #message{color:#8c281e;font-weight:600} .scroll{overflow-x:auto}
            </style>
            <body><main><header><h1>Earthquake Feed Explorer</h1>
            <a href="https://earthquake.usgs.gov/earthquakes/feed/v1.0/geojson.php">Data from the USGS earthquake feed</a>
            </header>
            <p id="message" role="alert"></p>
            <section><h2>Search the catalog</h2>
            <form id="filters">
              <label>Minimum magnitude<input id="magnitude" type="number" min="-10" max="15" step="any" placeholder="Any"></label>
              <label>Location contains<input id="place" maxlength="100"></label>
              <label>Sort by<select id="order"><option value="NEWEST">Newest</option><option value="STRONGEST">Strongest</option></select></label>
              <button>Search</button>
            </form>
            </section>
            <section><h2>Recent observations</h2>
            <p id="count" role="status">Loading catalog…</p>
            <div class="scroll"><table><thead><tr><th>Magnitude</th><th>Location</th><th>Depth (km)</th><th>Occurred (UTC)</th></tr></thead>
            <tbody id="results"></tbody></table></div>
            </section>
            <section><h2>Saved searches</h2>
            <form id="save">
              <label>Name<input id="search-name" maxlength="80" required></label>
              <button>Save current filters</button>
            </form>
            <ul id="saved"></ul>
            </section></main>
            <script>
            const byId = id => document.getElementById(id);
            const filters = () => ({
                minMagnitude: byId('magnitude').value === '' ? -10 : Number(byId('magnitude').value),
                place: byId('place').value,
                order: byId('order').value
            });
            const formatTime = new Intl.DateTimeFormat(undefined, {
                dateStyle: 'medium', timeStyle: 'medium', timeZone: 'UTC'
            });

            async function api(path, options) {
                const response = await fetch(path, options);
                if (response.status === 204) return;
                const body = await response.json();
                if (!response.ok) throw new Error(body.error ?? ('HTTP ' + response.status));
                return body;
            }

            async function showErrors(task) {
                byId('message').textContent = '';
                try {
                    await task();
                } catch (error) {
                    byId('message').textContent = error.message;
                }
            }

            let requestNumber = 0;
            async function search() {
                const request = ++requestNumber;
                const results = await api('/api/events?' + new URLSearchParams(filters()));
                if (request !== requestNumber) return;
                const rows = results.map(quake => {
                    const row = document.createElement('tr');
                    for (const value of [quake.magnitude.toFixed(1), quake.place,
                                         quake.depthKm.toFixed(1), formatTime.format(quake.occurredAt)]) {
                        const cell = row.insertCell();
                        cell.textContent = value;
                    }
                    return row;
                });
                byId('results').replaceChildren(...rows);
                byId('count').textContent = rows.length ? rows.length + ' observations shown.'
                    : 'No matching observations. Check the filters or let the ingestion service finish its first poll.';
            }

            function button(label, action) {
                const element = document.createElement('button');
                element.className = 'secondary';
                element.textContent = label;
                element.addEventListener('click', () => showErrors(action));
                return element;
            }

            async function savedSearches() {
                const searches = await api('/api/searches');
                const rows = searches.map(saved => {
                    const item = document.createElement('li');
                    item.append(button(saved.name, async () => {
                        byId('magnitude').value = saved.search.minMagnitude;
                        byId('place').value = saved.search.place;
                        byId('order').value = saved.search.order;
                        await search();
                    }), button('Delete ' + saved.name, async () => {
                        await api('/api/searches/' + saved.id, {method: 'DELETE'});
                        await savedSearches();
                    }));
                    return item;
                });
                byId('saved').replaceChildren(...rows);
            }

            byId('filters').addEventListener('submit', event => {
                event.preventDefault();
                showErrors(search);
            });
            byId('save').addEventListener('submit', event => {
                event.preventDefault();
                if (!byId('filters').reportValidity()) return;
                showErrors(async () => {
                    await api('/api/searches', {
                        method: 'POST',
                        headers: {'Content-Type': 'application/json'},
                        body: JSON.stringify({name: byId('search-name').value, ...filters()})
                    });
                    byId('search-name').value = '';
                    await savedSearches();
                });
            });
            showErrors(() => Promise.all([search(), savedSearches()]));
            </script></body></html>
            """;
}

