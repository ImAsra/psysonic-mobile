package dev.psysonic.player

/**
 * The TV screens' texts. German for the first stages; the plan's script will generate them
 * from the app's 16 locales (`src/locales`), keeping one source.
 */
object TvText {
  const val starting = "Psysonic startet …"
  const val loginTitle = "Mit deinem Server verbinden"
  const val loginLead = "Adresse, Benutzer und Passwort reichen. Alles Weitere richtet die App selbst ein."
  const val loginKeyboardHint = "öffnet die Tastatur im Feld"
  const val address = "Server-Adresse"
  const val user = "Benutzer"
  const val userPlaceholder = "Name"
  const val password = "Passwort"
  const val showPassword = "Passwort zeigen"
  const val hidePassword = "Passwort verbergen"
  const val signIn = "Anmelden"
  const val connecting = "Verbinde …"
  const val loginFailed = "Anmeldung fehlgeschlagen. Adresse und Zugangsdaten prüfen."

  const val library = "Bibliothek"
  const val start = "Start"
  const val search = "Suche"
  const val nowPlaying = "Jetzt läuft"
  const val randomMix = "Zufallsmix"
  const val luckyMix = "Lucky Mix"
  const val newReleases = "Neu"
  const val favorites = "Favoriten"
  const val albums = "Alben"
  const val artists = "Künstler"
  const val genres = "Genres"
  const val playlists = "Playlists"
  const val radio = "Radio"
  const val settings = "Einstellungen"

  const val continueListening = "Weiterhören"
  const val recentlyPlayed = "Zuletzt gespielt"
  const val random = "Zufällig"
  const val loading = "Lädt …"
  const val nothingYet = "Noch nichts da"
  const val notBuilt = "Diese Seite kommt in einer späteren Etappe."
  const val playing = "läuft"
  const val paused = "pausiert"
  const val play = "Abspielen"
  const val pause = "Pause"
  const val resume = "Weiter"
  const val next = "Nächster"
  const val previous = "Vorheriger"
  fun tracks(n: Int) = if (n == 1) "1 Titel" else "$n Titel"
}
