-- Muzik uygulaması veritabanı, sürüm 7. Sürüm 2: artist_info, sürüm 3: lyrics, sürüm 4: lyrics.translation ve songs.tagged_at, sürüm 5: lyrics.translation_edited, sürüm 6: lyrics.translation_source, sürüm 7: followed_artists ve playlists.cover_* eklendi (Room AutoMigration).
-- Room varlıkları bu şemayı birebir karşılamalı. SQLite üzerinde denendi (FTS4).

CREATE TABLE artists (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  name_key TEXT NOT NULL UNIQUE            -- TextKey.norm(name)
);

CREATE TABLE albums (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  name_key TEXT NOT NULL,
  artist_id INTEGER REFERENCES artists(id) ON DELETE SET NULL,
  year INTEGER,
  UNIQUE (name_key, artist_id)
);

CREATE TABLE songs (
  id INTEGER PRIMARY KEY AUTOINCREMENT,    -- tamsayı olmalı: FTS rowid'e bağlı, VACUUM metin anahtarda bağı bozar
  title TEXT NOT NULL,
  title_raw TEXT NOT NULL,                 -- etiketten ya da YouTube'dan gelen ham ad
  user_edited INTEGER NOT NULL DEFAULT 0,  -- 1 ise tarama ve temizleme bu satıra dokunmaz
  artist_id INTEGER REFERENCES artists(id) ON DELETE SET NULL,
  album_id INTEGER REFERENCES albums(id) ON DELETE SET NULL,
  track_no INTEGER,
  duration_ms INTEGER NOT NULL,
  media_uri TEXT NOT NULL UNIQUE,          -- MediaStore adresi; yalnız çevrimiçi çalınan şarkıda "youtube:KİMLİK"
  folder TEXT NOT NULL,
  size_bytes INTEGER NOT NULL,
  modified_at INTEGER NOT NULL,
  codec TEXT,
  bitrate INTEGER,
  lufs REAL,                               -- ölçülen ses yüksekliği; -70: ölçülemedi, sesi değiştirilmez
  peak_db REAL,
  cover_key TEXT,                          -- files/covers/{cover_key}_300.jpg ve _1080.jpg; NULL henüz aranmadı, boş metin kapak yok
  cover_color INTEGER,
  search_text TEXT NOT NULL,               -- norm(ad + sanatçı + albüm)
  video_id TEXT UNIQUE,                    -- YouTube'dan geldiyse
  channel_title TEXT,
  added_at INTEGER NOT NULL,
  missing INTEGER NOT NULL DEFAULT 0,      -- dosya gerçekten yoksa 1; satır silinmez
  liked INTEGER NOT NULL DEFAULT 0,
  never_play INTEGER NOT NULL DEFAULT 0,   -- "bir daha çalma"
  play_count INTEGER NOT NULL DEFAULT 0,
  last_played_at INTEGER,
  resume_ms INTEGER NOT NULL DEFAULT 0,    -- 20 dakikayı geçen parçalar için
  tagged_at INTEGER                        -- eksik etiketi en son ne zaman internette arandı; dosya değişince NULL
);
CREATE INDEX index_songs_artist_id ON songs(artist_id);
CREATE INDEX index_songs_album_id ON songs(album_id);
CREATE INDEX index_songs_added_at ON songs(added_at);
CREATE INDEX index_songs_last_played_at ON songs(last_played_at);

CREATE VIRTUAL TABLE songs_fts USING fts4(search_text, content=`songs`);
-- Room contentEntity kullanınca bu tetikleyicileri kendisi üretir.
CREATE TRIGGER songs_fts_bu BEFORE UPDATE ON songs BEGIN DELETE FROM songs_fts WHERE docid = OLD.rowid; END;
CREATE TRIGGER songs_fts_bd BEFORE DELETE ON songs BEGIN DELETE FROM songs_fts WHERE docid = OLD.rowid; END;
CREATE TRIGGER songs_fts_au AFTER UPDATE ON songs BEGIN INSERT INTO songs_fts(docid, search_text) VALUES (NEW.rowid, NEW.search_text); END;
CREATE TRIGGER songs_fts_ai AFTER INSERT ON songs BEGIN INSERT INTO songs_fts(docid, search_text) VALUES (NEW.rowid, NEW.search_text); END;

CREATE TABLE playlists (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  cover_key TEXT,                          -- tasarlanan kapak; NULL: şarkıların kapaklarından
  cover_color INTEGER,
  cover_design TEXT,                       -- yeniden düzenlemek için seçimler
  mix INTEGER NOT NULL DEFAULT 0           -- 1: bu listede şarkılar birbirine karışır
);

CREATE TABLE playlist_songs (
  playlist_id INTEGER NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
  song_id INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  position REAL NOT NULL,                  -- sürükleyince komşuların ortası
  added_at INTEGER NOT NULL,
  PRIMARY KEY (playlist_id, song_id)
);
CREATE INDEX index_playlist_songs_song_id ON playlist_songs(song_id);

CREATE TABLE mix_choices (                 -- listede art arda gelen iki şarkının elle kurulan geçişi; satır yoksa uygulama seçer
  playlist_id INTEGER NOT NULL REFERENCES playlists(id) ON DELETE CASCADE,
  from_song INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  to_song INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  style TEXT NOT NULL,                     -- MixStyle adı; 'NONE': geçiş yok
  length INTEGER NOT NULL,                 -- üst üste binende vuruş, sade geçişte saniye
  leave_s REAL NOT NULL,                   -- gidende sahnenin bırakıldığı saniye
  enter_s REAL NOT NULL,                   -- gelende sahnenin alındığı saniye
  PRIMARY KEY (playlist_id, from_song, to_song)
);
CREATE INDEX index_mix_choices_from_song ON mix_choices(from_song);
CREATE INDEX index_mix_choices_to_song ON mix_choices(to_song);

CREATE TABLE queue_items (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  song_id INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  position REAL NOT NULL,
  origin TEXT NOT NULL,                    -- 'user' (sıraya ekle) ya da 'context' (listeden)
  source_index INTEGER                     -- listedeki asıl sıra; karıştırma kapanınca buna dönülür
);
CREATE INDEX index_queue_items_position ON queue_items(position);
CREATE INDEX index_queue_items_song_id ON queue_items(song_id);

CREATE TABLE player_state (
  id INTEGER PRIMARY KEY NOT NULL CHECK (id = 1),
  queue_item_id INTEGER,
  position_ms INTEGER NOT NULL DEFAULT 0,
  shuffle INTEGER NOT NULL DEFAULT 0,
  repeat_mode INTEGER NOT NULL DEFAULT 0,
  context_type TEXT,                       -- 'all','album','artist','playlist','folder','liked','search','recent','played','forgotten','mix','youtube','downloads','smart'
  context_id TEXT,
  updated_at INTEGER NOT NULL
);

CREATE TABLE play_events (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  song_id INTEGER NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  started_at INTEGER NOT NULL,
  listened_ms INTEGER NOT NULL,
  end_reason TEXT NOT NULL,                -- 'completed','skipped','stopped'
  signals INTEGER NOT NULL DEFAULT 0,      -- neden bırakıldığı ve çalarken yapılanlar (DjSignal); 0: eski satır, bilinmiyor
  device TEXT                              -- sesin çıktığı aygıt; NULL bilinmiyor
);
CREATE INDEX index_play_events_song_id_started_at ON play_events(song_id, started_at);

CREATE TABLE downloads (
  id TEXT PRIMARY KEY NOT NULL,            -- aynı zamanda yt-dlp süreç kimliği
  video_id TEXT NOT NULL UNIQUE,
  url TEXT NOT NULL,
  title TEXT NOT NULL,
  channel_title TEXT,
  thumb_url TEXT,
  state TEXT NOT NULL,                     -- mimari.md bölüm 5
  progress REAL NOT NULL DEFAULT 0,
  client_mode TEXT NOT NULL DEFAULT 'fast',-- 'fast' = visionos, 'compat' = varsayılan
  attempt INTEGER NOT NULL DEFAULT 0,
  retry_at INTEGER,
  error_code TEXT,
  error_log TEXT,
  song_id INTEGER REFERENCES songs(id) ON DELETE SET NULL,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX index_downloads_state_created_at ON downloads(state, created_at);
CREATE INDEX index_downloads_song_id ON downloads(song_id);

CREATE TABLE search_cache (
  query_key TEXT NOT NULL,                 -- norm(sorgu) + '|' + bölge
  page_token TEXT NOT NULL DEFAULT '',
  json TEXT NOT NULL,
  fetched_at INTEGER NOT NULL,             -- API verisi en fazla 30 gün saklanır
  PRIMARY KEY (query_key, page_token)
);

CREATE TABLE api_usage (
  day_pt TEXT PRIMARY KEY NOT NULL,        -- America/Los_Angeles tarihi, YYYY-MM-DD
  searches INTEGER NOT NULL DEFAULT 0,
  units INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE artist_info (                 -- internetten alınan sanatçı bilgisi; çevrimdışı okunur
  artist_id INTEGER PRIMARY KEY NOT NULL REFERENCES artists(id) ON DELETE CASCADE,
  state TEXT NOT NULL,                     -- 'found', 'none' (bulunamadı), 'hidden' (kullanıcı yanlış dedi)
  mbid TEXT,                               -- MusicBrainz kimliği
  bio TEXT,                                -- Vikipedi girişi, düz metin
  bio_url TEXT,
  is_group INTEGER,
  place TEXT,
  begin_year INTEGER,                      -- kişide doğum, grupta kuruluş
  end_year INTEGER,
  genres TEXT,                             -- satır satır
  discography TEXT,                        -- satır satır: yıl, sekme, albüm adı
  image_key TEXT,                          -- files/covers içindeki anahtar
  image_color INTEGER,
  fetched_at INTEGER NOT NULL
);

CREATE TABLE lyrics (                      -- şarkı sözü; bir kez bulununca internetsiz okunur
  song_id INTEGER PRIMARY KEY NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  state TEXT NOT NULL,                     -- 'found', 'none', 'instrumental', 'hidden' (kullanıcı yanlış dedi)
  source TEXT NOT NULL,                    -- 'file' (etikete gömülü), 'lrclib'
  source_id INTEGER,                       -- LRCLIB kaydı
  content TEXT,                            -- LRC; kelime zamanı varsa <dd:ss.xxx>, zamansızsa düz metin
  offset_ms INTEGER NOT NULL DEFAULT 0,    -- söz bu kadar erken gelir
  fetched_at INTEGER NOT NULL,
  translation TEXT,                        -- Türkçesi; satır satır, sözün satırlarıyla aynı sırada
  translation_edited INTEGER NOT NULL DEFAULT 0, -- 1: kullanıcı en az bir satırı elle düzeltti
  translation_source TEXT                  -- 'deepl', 'deepl-fast', 'phone'; NULL: telefon kendiliğinden
);

CREATE TABLE followed_artists (            -- takip edilen sanatçılar; kitaplıkta şarkısı olmayabilir
  name_key TEXT PRIMARY KEY NOT NULL,      -- TextKey.norm(name)
  name TEXT NOT NULL,
  number TEXT,                             -- katalogdaki numarası; bilinmiyorsa NULL
  followed_at INTEGER NOT NULL
);

CREATE TABLE song_stories (                -- şarkının ansiklopediden kısa hikâyesi
  song_id INTEGER PRIMARY KEY NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  text TEXT,                               -- maddenin ilk cümleleri; NULL: bakıldı, yoktu
  url TEXT,
  fetched_at INTEGER NOT NULL
);

CREATE TABLE song_shapes (                 -- şarkıların birbirine karışması için ölçülenler; süreler saniye
  song_id INTEGER PRIMARY KEY NOT NULL REFERENCES songs(id) ON DELETE CASCADE,
  start_s REAL NOT NULL,                   -- ilk duyulan ses; end_s'ten küçük değilse dosya ölçülemedi
  end_s REAL NOT NULL,
  body_start_s REAL NOT NULL,              -- şarkının dolu bölümü
  body_end_s REAL NOT NULL,
  head_first_s REAL,                       -- ilk 50 saniyede bir ölçü başı
  head_period_s REAL,                      -- iki vuruşun arası
  head_trust REAL,                         -- vuruşların doğru olma ihtimali, 0-1
  tail_first_s REAL,                       -- son 50 saniye için aynısı
  tail_period_s REAL,
  tail_trust REAL,
  music_key INTEGER,                       -- 0-11 majör, 12-23 minör
  head_bar REAL,                           -- ölçü başının doğru olma ihtimali, 0-1
  tail_bar REAL,
  method INTEGER NOT NULL DEFAULT 0,       -- ölçen yöntem; eskisi yeniden ölçülür
  sound TEXT,                              -- sesin tınısı, virgülle ayrılmış sayılar; boş: çıkarılamadı, NULL: daha ölçülmedi
  hook TEXT                                -- nakarat: "nakarat;baş;son;baştaki vuruş;sondaki vuruş;son nakaratın bitişi"; boş: bulunamadı, NULL: daha aranmadı
);
