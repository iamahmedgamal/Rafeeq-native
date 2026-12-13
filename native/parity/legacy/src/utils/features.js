// Build-time feature switch. The Google Play flavour (VITE_PLAY_BUILD=1) ships without any health feature
// (medication, vaccines, temperature, growth, lab results, first aid, the family hub that holds them).
// The GitHub/website build keeps everything. Use this single constant everywhere; never re-read the env var.
export const HEALTH_FEATURES = import.meta.env?.VITE_PLAY_BUILD !== '1'
// Picks the full text for the website/GitHub build and the neutral text for the Play build.
export const hx = (full, play) => (HEALTH_FEATURES ? full : play)
