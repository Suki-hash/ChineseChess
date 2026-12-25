# Third-party notices

## Pikafish engine

ChineseChess optionally bundles the ARM64 command-line engine **Pikafish**.

- Upstream: https://github.com/official-pikafish/Pikafish
- Pinned source revision: `6a618649dce17c45bc8adf4e30161fbcc406a164`
- License: GNU General Public License v3.0 (GPL-3.0)
- The matching license and AUTHORS file are copied into the APK at `assets/licenses/` by the Android CI workflow.
- The exact corresponding upstream source revision is available at the URL above. The engine is built from source in GitHub Actions using Android NDK 28.2.13676358, `ARCH=arm64-universal`, and `COMP=ndk`.

Pikafish is a separate UCI process. ChineseChess communicates with it through standard input/output using the UCI protocol. The app can also use its own Kotlin engine without starting Pikafish.

## Pikafish NNUE network

The NNUE evaluation network is bundled in the APK at `assets/engines/pikafish.nnue`. On first use it is copied to the app's private files directory and SHA-256 verified. No runtime network access is required.

- Upstream asset: https://github.com/official-pikafish/Networks/releases/download/master-net/pikafish.nnue
- Pinned SHA-256: `071aefc0730e124876a97609a4a75624d62fa5d3155858c9646a1a8272e9e458`
- Pinned size: 50,308,806 bytes
- License notice: https://github.com/official-pikafish/Networks

The NNUE weights have a separate license from the engine source. The upstream notice permits legal use and prohibits commercial use without permission. Users must comply with that notice when using the weights.

## Reproducible build inputs

The Android workflow pins the Pikafish source revision and verifies the NNUE asset checksum before packaging the engine. If either upstream input changes, update this document and the corresponding pinned values together, then run the engine compatibility tests.
