import torch
from torch import nn

class ConvBlock(nn.Module):
    def __init__(self, c_in, c_out):
        super().__init__()

        self.net = nn.Sequential(
            nn.Conv2d(c_in, c_out, 3, padding=1, bias=False),
            nn.GroupNorm(8, c_out),
            nn.ReLU(inplace=True),

            nn.Conv2d(c_out, c_out, 3, padding=1, bias=False),
            nn.GroupNorm(8, c_out),
            nn.ReLU(inplace=True),
        )

    def forward(self, x):
        return self.net(x)


class UpBlock(nn.Module):
    def __init__(self, c_in, c_skip, c_out):
        super().__init__()
        self.conv = ConvBlock(c_in + c_skip, c_out)

    def forward(self, x, skip):
        x = nn.functional.interpolate(
            x,
            size=skip.shape[-2:],
            mode="bilinear",
            align_corners=False,
        )

        return self.conv(torch.cat([x, skip], dim=1))


class UNetResNet18(nn.Module):
    def __init__(self, classes):
        super().__init__()

        from torchvision.models import resnet18

        self.backbone = resnet18(weights=None)
        self.up3 = UpBlock(512, 256, 256)
        self.up2 = UpBlock(256, 128, 128)
        self.up1 = UpBlock(128, 64, 64)
        self.up0 = UpBlock(64, 64, 48)

        self.head = nn.Sequential(
            nn.Upsample(
                scale_factor=2,
                mode="bilinear",
                align_corners=False,
            ),
            ConvBlock(48, 32),
            nn.Conv2d(32, classes, 1),
        )

    def forward(self, x):
        b = self.backbone

        x0 = b.relu(b.bn1(b.conv1(x)))
        x1 = b.layer1(b.maxpool(x0))
        x2 = b.layer2(x1)
        x3 = b.layer3(x2)
        x4 = b.layer4(x3)

        z = self.up3(x4, x3)
        z = self.up2(z, x2)
        z = self.up1(z, x1)
        z = self.up0(z, x0)

        return self.head(z)