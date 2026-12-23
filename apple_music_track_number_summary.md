# Apple Music Track Number Parsing Summary

## Overall Goal
Integrate Apple Music playlist track number parsing into the BitChord Android app, ensuring that `AppleMusicPlaylistTrack` objects include the track number from the Apple Music API response.

## Key Changes Made

### 1. Updated `AppleMusicPlaylistTrack` Data Class
**File:** `app/src/main/java/com/liora/android/data/apple/AppleMusicPlaylistRepository.kt`
- Added `val trackNumber: Int? = null` parameter to the data class
- Position: Line 35-42

### 2. Updated `parseLibraryTrack` Function
**File:** `app/src/main/java/com/liora/android/data/apple/AppleMusicPlaylistRepository.kt`
- Added extraction of `trackNumber` from Apple Music API response attributes
- Uses `attributes.optInt("trackNumber")` to safely extract the track number
- Position: Lines 493-502
- Now passes `trackNumber` to the `AppleMusicPlaylistTrack` constructor

### 3. Updated `parsePage` Function
**File:** `app/src/main/java/com/liora/android/data/apple/AppleMusicPlaylistRepository.kt`
- Added extraction of `trackNumber` from public playlist/album HTML page JSON
- Uses `track["trackNumber"]?.let { it.toString().toIntOrNull() }` to safely extract and convert the track number
- Position: Lines 572-578
- Now passes `trackNumber` to the `AppleMusicPlaylistTrack` constructor

## Data Flow

### Apple Music API Response → `AppleMusicPlaylistTrack`

**For library tracks (`parseLibraryTrack`):**
```
JSONObject attributes
  → optInt("trackNumber") → Int?
  → AppleMusicPlaylistTrack(trackNumber = ...)
```

**For public playlists/albums (`parsePage`):**
```
JsonObject track
  → track["trackNumber"] → JsonElement?
  → ?.let { it.toString().toIntOrNull() } → Int?
  → AppleMusicPlaylistTrack(trackNumber = ...)
```

## Impact
- `AppleMusicPlaylistTrack` objects now carry track number information
- Track numbers can be displayed in the UI when showing Apple Music playlists
- Consistent with the existing `trackNumber` field pattern used throughout the codebase
- Follows the same pattern as `parseLibraryTrack` which already extracts other track metadata (title, artist, album, duration, artwork)

## Build Status
✅ Project compiles successfully with all changes
✅ No compilation errors
✅ All `AppleMusicPlaylistTrack` instantiations include the `trackNumber` parameter