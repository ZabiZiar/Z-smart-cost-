# Z Smart Cast — Android RTSP to HLS bridge (beta)

Local companion for ScreenStream. Receives H.264 RTSP on the same Android phone, remuxes video without re-encoding, optionally encodes AAC audio, and serves MPEG-TS HLS over trusted Wi-Fi. No Termux, root or cloud required after installation.

## Build
Actions → Build Z Smart Cast APK → Run workflow. Manual builds and a build on workflow-file changes; check your GitHub Actions quota before starting. APK artifact is kept for one day. Debug APK; build and receiver compatibility not yet verified.

## Use
Start ScreenStream in RTSP server mode (H.264, AAC if available). In Z Smart Cast enter the Wi-Fi RTSP address of this phone, start bridge and wait for HLS ready. Test the HTTP URL in VLC, then export the M3U to USB and import in StarSat Local IPTV. Stop both apps when done. Local HLS is unencrypted and unauthenticated; use only your trusted private Wi-Fi. No internet port forwarding. Protected app content may not capture. HLS adds latency. If the phone IP changes, restart and export a new playlist. If audio causes failure, try video-only.

## FFmpeg
Upstream FFmpeg LGPL build, no GPL/nonfree options. Source and build instructions are in scripts/build-ffmpeg.sh; see https://ffmpeg.org/legal.html. FFmpeg license bundled by build script. Source project is beta; no guarantee of successful APK build or StarSat playback.

## Direct Video Cast (beta)
Stop any current cast. Enter the current Wi-Fi address of this phone in the RTSP address field (only its host is used for direct mode). Choose SELECT LOCAL VIDEO & CAST and pick a local H.264 video. ScreenStream is not required. The app remuxes the original H.264 video and encodes audio to AAC at 192 kbps, prepares a VOD HLS playlist on the phone, and serves it from the same local URL. Wait until Video ready, then play Z Smart Cast on the receiver. Beta limit: up to 1 GiB source, subject to available storage; temporary files are removed when stopped. Playback is controlled by the receiver, not synchronized to another player on the phone. Orientation metadata and receiver codec support may affect playback. Avoid sensitive media: use only a trusted private Wi-Fi. No port forwarding.

## 0.2 Live beta — one-time TV setup
Open Z Smart Cast → Start TV Channel. Save TV M3U File and import it once in StarSat Local IPTV. Keep that channel open. The app discovers its own Wi-Fi IPv4 address and uses a stable private URL on port 8091 with a locally generated token. Keep the phone's Wi-Fi IP stable using a DHCP reservation; no router port forwarding. Select one or several local H.264 videos, or share a video from Gallery to Z Smart Cast. A rolling HLS playlist broadcasts a silent standby picture between videos, with monotonic media sequence and discontinuities. Play/Pause pauses the broadcast position by switching to standby; Next/Previous/Replay switch source segments. Receiver buffering means controls are delayed, not synchronized remote-control commands. Audio is AAC stereo 192 kbps. Original H.264 bitstream is copied, subject to receiver support and rotation metadata limitations. Files up to 1 GiB each and keyframe spacing up to about 10 seconds, subject to storage. A video is prepared in full before playback. Only the chosen media is served on the local Wi-Fi; URL token is not encryption. Stop sharing when done. If the receiver cannot follow discontinuities or reconnect after a server restart, reopen the channel or use Classic mode. Version 0.2 did not implement photos or music. See 0.3 below. Classic ScreenStream and VOD remain available. CI includes a standalone Java timeline test and restores the standby clip at build time. Android runtime and physical receiver still need testing.

## 0.3 Live beta
Use **Live** first. The saved M3U also includes two experimental alternatives.
* MPEG-TS follows the broadcast over one persistent HTTP socket. Decoder support for timestamp and format changes varies.
* Direct HTTP serves the single file selected with the Direct button, with byte ranges. Open that channel after selection. This avoids transcoding and local copies. Requires a seekable file with known size. Use TV playback controls. Switch back to Live and select media for phone controls.
* Live adds segment-based seeking, saved Files playlists, JPEG/PNG stills (10 seconds of MPEG-2 video) and music with black video. Saved lists use persistent Android file permissions. Files must remain accessible. Stop sharing to close all Live endpoints. Video preparation still needs temporary space and may take time. The phone can wait for the same Wi-Fi address to return. Receiver reconnection is firmware-dependent.
* The last client IP and request type are network evidence only. No guarantee that the TV decoded audio or video. No firmware changes, device scan, native screen capture, Xtream API or TV volume commands. Classic mode is a separate, unauthenticated LAN server. Keep it off when not in use.

The runner needs no host FFmpeg installation. Restore the clip using the workflow base64/gzip step before a local Gradle build. To regenerate it with desktop FFmpeg, run the command below and update the workflow checksum.

```sh
ffmpeg -f lavfi -i color=c=black:s=640x360:r=25 -f lavfi -i anullsrc=r=48000:cl=stereo -t 2 -c:v libx264 -profile:v baseline -pix_fmt yuv420p -g 50 -c:a aac -b:a 64k -f mpegts idle.ts
gzip -nc idle.ts | base64 > scripts/idle.ts.gz.b64
sha256sum idle.ts
```
