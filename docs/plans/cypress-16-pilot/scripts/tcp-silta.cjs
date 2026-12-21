const net = require('node:net');

function tarkistaPostgresql(portti = 5432) {
    return new Promise((resolve, reject) => {
        const yhteys = net.connect({ host: '127.0.0.1', port: portti });
        let valmis = false;

        function lopeta(virhe, vastaus) {
            if (valmis) return;
            valmis = true;
            yhteys.destroy();
            if (virhe) reject(virhe); else resolve(vastaus);
        }

        yhteys.setTimeout(10000);
        yhteys.once('connect', () => {
            const pyynto = Buffer.alloc(8);
            pyynto.writeUInt32BE(8, 0);
            pyynto.writeUInt32BE(80877103, 4);
            yhteys.write(pyynto);
        });
        yhteys.once('data', pala => {
            const vastaus = String.fromCharCode(pala[0]);
            lopeta(['S', 'N'].includes(vastaus) ? null : new Error('Odottamaton PostgreSQL-protokollavastaus'), vastaus);
        });
        yhteys.once('timeout', () => lopeta(new Error('PostgreSQL-yhteystarkistus aikakatkaistiin')));
        yhteys.once('error', virhe => lopeta(virhe));
        yhteys.once('end', () => lopeta(new Error('PostgreSQL-yhteys suljettiin ennen vastausta')));
    });
}

async function kaynnistaSilta({ proxyOsoite = process.env.http_proxy || process.env.HTTP_PROXY, portti = 5432 } = {}) {
    if (!proxyOsoite) throw new Error('TCP-silta edellyttää HTTP_PROXY-asetusta; suora reitti valitaan erikseen.');
    const proxy = new URL(proxyOsoite);
    if (proxy.protocol !== 'http:' || proxy.username || proxy.password) {
        throw new Error('TCP-silta edellyttää tunnuksetonta HTTP-proxyä.');
    }
    const yhteydet = new Set();

    function seuraa(yhteys) {
        yhteydet.add(yhteys);
        yhteys.once('close', () => yhteydet.delete(yhteys));
        return yhteys;
    }

    const palvelin = net.createServer(asiakas => {
        seuraa(asiakas);
        asiakas.pause();
        const ylavirta = seuraa(net.connect({ host: proxy.hostname, port: Number(proxy.port || 80) }));
        let otsakkeet = Buffer.alloc(0);
        const sulje = () => {
            asiakas.destroy();
            ylavirta.destroy();
        };
        asiakas.once('error', sulje);
        asiakas.once('close', () => ylavirta.destroy());
        ylavirta.once('error', sulje);
        ylavirta.once('close', () => asiakas.destroy());
        ylavirta.setTimeout(10000, sulje);
        ylavirta.once('connect', () => ylavirta.write('CONNECT localhost:5432 HTTP/1.1\r\nHost: localhost:5432\r\n\r\n'));

        function kasitteleOtsakkeet(pala) {
            otsakkeet = Buffer.concat([otsakkeet, pala]);
            if (otsakkeet.length > 65536) return sulje();
            const loppu = otsakkeet.indexOf('\r\n\r\n');
            if (loppu === -1) return;
            const tilarivi = otsakkeet.subarray(0, loppu).toString('ascii').split('\r\n')[0];
            if (!/^HTTP\/1\.[01] 200\b/.test(tilarivi)) return sulje();
            ylavirta.removeListener('data', kasitteleOtsakkeet);
            ylavirta.setTimeout(0);
            const loppuosa = otsakkeet.subarray(loppu + 4);
            if (loppuosa.length) asiakas.write(loppuosa);
            asiakas.pipe(ylavirta);
            ylavirta.pipe(asiakas);
            asiakas.resume();
        }

        ylavirta.on('data', kasitteleOtsakkeet);
    });
    await new Promise((resolve, reject) => {
        palvelin.once('error', reject);
        palvelin.listen(portti, '127.0.0.1', resolve);
    });
    return {
        portti: palvelin.address().port,
        async sulje() {
            for (const yhteys of yhteydet) yhteys.destroy();
            await new Promise((resolve, reject) => palvelin.close(virhe => virhe ? reject(virhe) : resolve()));
        },
    };
}

module.exports = { kaynnistaSilta, tarkistaPostgresql };

if (require.main === module) {
    (async () => {
        const silta = await kaynnistaSilta();
        try {
            console.log('PostgreSQL SSLRequest: ' + await tarkistaPostgresql(silta.portti) + '; ei kirjautumista tai SQL:ää.');
        } finally {
            await silta.sulje();
            console.log('TCP-silta ja sen yhteydet suljettu.');
        }
    })().catch(virhe => {
        console.error(virhe.message);
        process.exitCode = 1;
    });
}
