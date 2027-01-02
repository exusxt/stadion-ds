# Stadium4x for Stadion DS on Android

The Windows archive includes Python and Pillow. Linux needs Python 3.11+ and Pillow (bundled for Debian 13 CPython 3.13 x86-64). Install [chaiNNer 0.26.1](https://github.com/chaiNNer-org/chaiNNer/releases/tag/v0.26.1) and PyTorch in its dependency manager. Use CUDA on NVIDIA.

1. Extract the archive and run Stadium4x.cmd or bash Stadium4x.sh. Choose 1 and select the single verified .z64 you play. Move any existing Stadium4x project first. The default project is C:\Stadium4x or ~/Stadium4x.
2. Optional — enable capture in Tools → Stadion DS on Android, visit the scenes you need and disable capture for the next launch. Copy the numbered directory from Android/data/io.github.exusxt.stadionds/files/Stadium4x-Capture/ using USB or adb pull. Choose 2 and select one .rgba file there to import the whole directory. Keep its number. Images already indexed are skipped. No capture is required for the mode selection background or supported Pokémon color variants. Capture can cause stutter and records only encountered textures. Keep captures private, as they may contain player information.
3. Open workflows 01–04 from the project in order, skipping empty groups. Run each to completion. Keep the project in place, preserve names and transparency and use 4× output. The workflows use TextureDAT2, Siax and Lanczos.
4. Choose 3. Copy the resulting .sds4 to the Thor. Select the same ROM, open Tools → Stadion DS and import the file. Start a game. Unmatched textures use the originals. Do not distribute extracted assets.

CLI examples (use the same --folder on each call)

    python3 builder.py export --rom game.z64
    python3 builder.py capture --capture /path/to/6
    python3 builder.py build

Adapted from [Stadium4x](https://github.com/exusxt/PokemonStadiumRecomp/tree/main/tools/stadium4x), GPLv3, see COPYING. The metadata contains geometry and archive references only. generate.py refreshes the archive indices from a developer's USA 1.0 dump and the existing geometry. No extra dump is needed to run the builder.
### Models and source setup

The portable ZIP contains the following unmodified weights under shorter file names. For a source checkout, use Python 3.13 with Pillow 13 and put these files under `Models` next to `builder.py`. The builder verifies both SHA-256 values before copying.

- [4xTextureDAT2_otf](https://github.com/Phhofm/models/releases/tag/4xTextureDAT2_otf) by Philip Hofmann (Helaman), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Use the SafeTensors file as `TextureDAT2.safetensors`.
- [4x NMKD Siax CX](https://openmodeldb.info/models/4x-NMKD-Siax-CX) by Nmkd, [WTFPL](https://www.wtfpl.net/txt/copying/). Use the PyTorch file as `Siax.pth`.

## Battle effects — adding them to an existing pack

Earlier builders missed most textures of the battle effects, such as Surf's water, beams, flames and sparks. Current ones find them in the ROM (160 additional pictures with USA 1.0). Follow the steps below with your existing project: option **4**, the printed Update workflow, option **3**, then import the new pack on the Thor. Only the new pictures are upscaled. Until then, the app enlarges missing effect textures smoothly by itself, and existing packs keep working.

## V4 — updating an existing project

Back up your pack. Leave the project in place and unzip the new builder separately. If you have extra captures, import them with **2** before the update. Choose **4** and select the exact original ROM. Run only the numbered **Update** workflows printed by the builder (06–09, skipping finished groups), then choose **3**. Each workflow reads a separate folder of pending PNGs and writes to the usual Output group. Keep the update folders until the workflows finish. A fresh export already includes the additions in 01–04.

V4 adds support for the Japanese ROM with 152 icons, 2,503 model images and 39 JPEGs, including the four island backgrounds. It retains the six font sizes and shared graphics. Some Japanese UI and the differently arranged final model bank are still omitted. Existing Japanese projects can use option 4. A single corresponding ROM is sufficient for each project.

With the updated Android loader, existing international packs can reuse their full island backgrounds and base Pokémon textures. No second upscale or manual recording is required for these features. Variants are applied at runtime. Exact texture matches, including previous captures, take priority. Missing entries retain their original resolution.
