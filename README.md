# Z Smart Cast — Android RTSP to HLS bridge (beta)

Local companion for ScreenStream. Receives H.264 RTSP on the same Android phone, remuxes video without re-encoding, optionally encodes AAC audio, and serves MPEG-TS HLS over trusted Wi-Fi. No Termux, root or cloud required after installation.

## Build
Actions → Build Z Smart Cast APK → Run workflow. Manual builds only; check your GitHub Actions quota before starting. APK artifact is kept for one day. Debug APK; build and receiver compatibility not yet verified.

## Use
Start ScreenStream in RTSP server mode (H.264, AAC if available). In Z Smart Cast enter the Wi-Fi RTSP address of this phone, start bridge and wait for HLS ready. Test the HTTP URL in VLC, then export the M3U to USB and import in StarSat Local IPTV. Stop both apps when done. Local HLS is unencrypted and unauthenticated; use only your trusted private Wi-Fi. No internet port forwarding. Protected app content may not capture. HLS adds latency. If the phone IP changes, restart and export a new playlist. If audio causes failure, try video-only.

## FFmpeg
Upstream FFmpeg LGPL build, no GPL/nonfree options. Source and build instructions are in scripts/build-ffmpeg.sh; see https://ffmpeg.org/legal.html. FFmpeg license bundled by build script. Source project is beta; no guarantee of successful APK build or StarSat playback.
