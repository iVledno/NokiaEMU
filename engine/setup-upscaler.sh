#!/bin/bash
# Installs the picture upscaler used to build the photo skin (phones/n95-8gb-photo/make-skin.bat):
# PyTorch (CPU), spandrel and the Real-ESRGAN x4plus model from its authors' release page.
# Run inside WSL as root. Everything goes to /root/.nokiaemu/sr.
set -e
export DEBIAN_FRONTEND=noninteractive
apt-get install -y -q python3-venv python3-pip >/dev/null 2>&1 || { apt-get update -q >/dev/null; apt-get install -y -q python3-venv python3-pip >/dev/null; }
mkdir -p /root/.nokiaemu/sr/models /root/.nokiaemu/sr/work && cd /root/.nokiaemu/sr
[ -d venv ] || python3 -m venv venv
./venv/bin/pip install -q --index-url https://download.pytorch.org/whl/cpu torch torchvision
./venv/bin/pip install -q spandrel pillow numpy
[ -s models/RealESRGAN_x4plus.pth ] || curl -sSL -o models/RealESRGAN_x4plus.pth \
    https://github.com/xinntao/Real-ESRGAN/releases/download/v0.1.0/RealESRGAN_x4plus.pth
./venv/bin/python -c "import torch, spandrel; print('upscaler ready: torch', torch.__version__)"
