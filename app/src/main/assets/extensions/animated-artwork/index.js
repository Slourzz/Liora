// Portadas animadas de Apple Music para Liora.
//
// La extensión pregunta a la API pública del proyecto
// apple-music-animated-artworks. Esa API busca por artista y álbum, así que
// cuando la canción no trae un álbum fiable se resuelve antes con el catálogo
// de iTunes (título + artista -> álbum). Liora comprueba el dominio de la
// respuesta, reproduce el HLS y cachea el resultado por canción.

var ART_API = 'https://artwork.m8tec.top/api/v1/artwork/search';
var ITUNES_API = 'https://itunes.apple.com/search';

function encode(value) {
    return encodeURIComponent(String(value === null || value === undefined ? '' : value));
}

function getJson(url) {
    try {
        var response = host.http('GET', url, null, { 'Accept': 'application/json' }, false);
        if (!response || !response.ok) return null;
        return JSON.parse(response.body);
    } catch (error) {
        host.log.warn('Petición fallida (' + url + '): ' + error);
        return null;
    }
}

function artworkFor(artist, album) {
    if (!artist || !album) return null;
    var data = getJson(ART_API + '?artist=' + encode(artist) + '&album=' + encode(album));
    if (!data || !data.url) return null;
    return {
        url: data.url,
        urlTall: data.url_tall || null
    };
}

// Los álbumes que propone iTunes para una canción, del más probable al menos.
function albumsFromItunes(artist, title) {
    var data = getJson(
        ITUNES_API + '?term=' + encode(artist + ' ' + title) + '&entity=song&limit=8'
    );
    if (!data || !data.results) return [];
    var wanted = String(title).toLowerCase();
    var albums = [];
    for (var i = 0; i < data.results.length; i++) {
        var result = data.results[i];
        var album = result && result.collectionName;
        if (!album || albums.indexOf(album) !== -1) continue;
        // La coincidencia exacta de título va primero: suele ser el disco
        // original y no una recopilación.
        var track = String(result.trackName || '').toLowerCase();
        if (track === wanted) albums.unshift(album);
        else albums.push(album);
    }
    return albums.slice(0, 4);
}

function getAnimatedArtwork(params) {
    var title = (params && params.title) || '';
    var artist = (params && params.artist) || '';
    var album = (params && params.album) || '';

    if (!artist) return null;

    // 1. El álbum que ya trae la pista. Si viene vacío o no es más que el
    //    título del sencillo, la API lo rechaza o no lo encuentra.
    if (album && album.toLowerCase() !== title.toLowerCase()) {
        var direct = artworkFor(artist, album);
        if (direct) return direct;
    }

    // 2. iTunes traduce «canción» a «álbum» y se vuelve a preguntar.
    if (title) {
        var albums = albumsFromItunes(artist, title);
        for (var i = 0; i < albums.length; i++) {
            var found = artworkFor(artist, albums[i]);
            if (found) return found;
        }
    }

    return null;
}

function initialize(config) {
    host.log.info('Portadas animadas listas para ' + (config ? config.displayName : 'Liora'));
    return { ok: true };
}

function cleanup() {
    return { ok: true };
}

registerExtension({
    initialize: initialize,
    cleanup: cleanup,
    getAnimatedArtwork: getAnimatedArtwork
});
