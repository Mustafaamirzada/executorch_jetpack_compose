# imgpreds — Persian Sign Language Finger-Spelling Recognition

An offline, real-time **finger-spelling recognizer for Persian Sign Language (PSL)**. Point your phone camera at a hand, and the app recognizes which Persian letter is being fingerspelled — fully on-device, with no internet or cloud required.

| Camera Screen | Prediction Result |
|:---:|:---:|
| ![Camera Screen](screenshots/camera%20screen.jpg) | ![Prediction Result](screenshots/prediction%20result.jpg) |

---

## ✨ What It Does

- **Real-time recognition** — live camera frames are analyzed continuously (with FPS monitoring).
- **35-class finger-spelling** — recognizes Persian alphabet handshapes: `آ ا ب پ ت ث ج چ ح خ د ذ ر ز ژ س ش ص ض ط ظ ع غ ف ق ک گ ل لا م ن و ها ه ی`.
- **Top-3 predictions** — displays the best matches with confidence scores (softmax-normalized).
- **100% on-device** — model runs locally via ExecuTorch; no data ever leaves the phone.
- **Low-latency** — optimized for mobile inference on a 224×224 input.

## 🛠 Tech Stack

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose + Material 3 |
| Camera | CameraX (camera-compose) |
| ML Runtime | **PyTorch ExecuTorch** (`.pte` model) |
| Model | MobileNet (224×224 input, 35 classes) |
| Hand Detection | OpenCV 4.12 — Haar Cascade (`hand.xml`) |
| Architecture | MVVM (ViewModel + StateFlow-style Compose state) |

## 🏗 Architecture

```
┌─────────────────────────────────────────────────────────┐
│                     MainActivity                        │
│            (Compose entry point, edge-to-edge)          │
└───────────────────────────┬─────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────┐
│                    UI Layer (Compose)                   │
│  ┌───────────────────────────────────────────────────┐  │
│  │  CameraCaptureScreen   /   CameraPreviewScreen    │  │
│  │  PhotoAnalysisDialog   /   PredictionCard         │  │
│  └───────────────────────────────────────────────────┘  │
│         Renders predictions, confidence, FPS, errors    │
└───────────────────────────┬─────────────────────────────┘
                            │ observes state
┌───────────────────────────▼─────────────────────────────┐
│                 ViewModel Layer (MVVM)                  │
│  ┌──────────────────────┐  ┌─────────────────────────┐  │
│  │   CameraViewModel    │  │     PhotoViewModel      │  │
│  │  • Live frame loop   │  │  • Single photo mode    │  │
│  │  • FPS tracking      │  │  • Results dialog       │  │
│  │  • Frame skipping    │  │                         │  │
│  └──────────┬───────────┘  └────────────┬────────────┘  │
│             │  UiState: Idle ▸ Loading ▸ Ready ▸       │
│             │            Success / Error               │
└─────────────┼───────────────────────────┼──────────────┘
              │                           │
┌─────────────▼───────────────────────────▼──────────────┐
│                      Data Layer                         │
│  ┌───────────────────────────────────────────────────┐  │
│  │              PhotoModelExecutor                   │  │
│  │  • Loads .pte model from assets (cached)          │  │
│  │  • Center-crop ▸ resize to 224×224                │  │
│  │  • Bitmap → CHW float tensor ([1,3,224,224])      │  │
│  │  • ExecuTorch forward() inference                 │  │
│  │  • Softmax ▸ top-3 predictions                    │  │
│  └───────────────────────────────────────────────────┘  │
│  ┌──────────────┐  ┌─────────────────────────────────┐  │
│  │  ExecuTorch  │  │   OpenCV Haar Cascade (hand.xml)│  │
│  │  Module.load │  │   Hand region detection         │  │
│  └──────────────┘  └─────────────────────────────────┘  │
└─────────────────────────────────────────────────────────┘
```

### Project Structure

```
imgpreds/
├── src/main/
│   ├── assets/
│   │   ├── Pytorch_MyMobile_Net_Original_model_224.pte   # ExecuTorch model
│   │   ├── hand.xml                                      # OpenCV hand cascade
│   │   └── fonts/                                        # Vazirmatn (Persian font)
│   ├── java/com/example/imgpreds/
│   │   ├── MainActivity.kt
│   │   ├── data/ModelExecutor.kt          # Inference pipeline
│   │   ├── viewmodel/
│   │   │   ├── CameraViewModel.kt         # Live camera state
│   │   │   └── PhotoViewModel.kt          # Photo analysis state
│   │   ├── ui/
│   │   │   ├── screens/                   # Camera & preview screens
│   │   │   ├── components/PredictionCard.kt
│   │   │   └── theme/                     # Material 3 theming
│   └── AndroidManifest.xml
├── screenshots/                           # App screenshots
└── build.gradle.kts
```

### Inference Pipeline

1. **Frame capture** — CameraX delivers preview frames; frames are skipped while a previous inference is still running (`AtomicBoolean` guard) to keep the UI smooth.
2. **Preprocessing** — center-crop to square, resize to 224×224, normalize RGB to `[0, 1]`, convert to CHW float tensor.
3. **Inference** — ExecuTorch `Module.forward()` runs the MobileNet model on-device.
4. **Post-processing** — softmax over 35 logits, keep top-3 predictions with confidence > 0.1.
5. **UI update** — results posted back to the main thread; Compose state triggers recomposition.

## 🌍 Real-Life Use Cases

- **Deaf & hard-of-hearing communication** — helps hearing people who don't know PSL have basic conversations with Deaf individuals by reading finger-spelled letters in real time.
- **Education** — a self-training tool for students of Persian sign language: practice fingerspelling and get instant feedback on whether the handshape is correct.
- **Classrooms & workshops** — teachers can verify students' letter formations without manually checking each learner.
- **Accessibility kiosks** — could be embedded in banks, hospitals, or government offices to assist Deaf visitors who rely on fingerspelling.
- **Video-call accessibility** — the lightweight on-device design makes it suitable for integration into communication apps.
- **Offline & privacy-first environments** — because everything runs on-device, it works without internet and never uploads images — important for sensitive or low-connectivity settings.

## 🚀 Getting Started

### Prerequisites
- Android Studio (Ladybug or newer)
- Android SDK 36, min SDK 24
- A device with a camera (or emulator with webcam)

### Build & Run
```bash
git clone <repo-url>
cd imgpreds
# Open in Android Studio and run, or:
./gradlew assembleDebug
```

### Training Your Own Model
The app consumes an ExecuTorch-exported `.pte` file. To retrain:
1. Fine-tune a MobileNet classifier on a 35-class Persian fingerspelling dataset (224×224 RGB, normalized to `[0,1]`).
2. Export with `torch.export` and lower to ExecuTorch for the `xnnpack` backend.
3. Replace `assets/Pytorch_MyMobile_Net_Original_model_224.pte` and update `CLASS_LABELS` in `ModelExecutor.kt` if your class set changes.

## 🔭 Roadmap
- [ ] Temporal smoothing to stabilize predictions across frames
- [ ] Sentence builder — chain letters into words
- [ ] Word-level (non-fingerspelled) PSL sign recognition
- [ ] Text-to-speech output for hands-free conversation

## 📄 License
This project is available for educational and accessibility purposes.

---

*Built with ❤️ using Jetpack Compose, CameraX, OpenCV, and PyTorch ExecuTorch.*
