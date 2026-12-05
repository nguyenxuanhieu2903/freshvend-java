import sharp from 'sharp';
import path from 'path';

const items = [
  {
    input: 'C:/Users/ASUS/.gemini/antigravity/brain/734553a4-4c19-4af3-9809-9cc58ee024e2/foliage_bottom_left_1794785561386.jpg',
    output: 'C:/Users/ASUS/Vending Machine Prototype/frontend/public/images/landing/foliage_bottom_left.png',
  },
  {
    input: 'C:/Users/ASUS/.gemini/antigravity/brain/734553a4-4c19-4af3-9809-9cc58ee024e2/foliage_bottom_right_1794785575370.jpg',
    output: 'C:/Users/ASUS/Vending Machine Prototype/frontend/public/images/landing/foliage_bottom_right.png',
  },
];

async function processImage(inputPath, outputPath) {
  const { data, info } = await sharp(inputPath)
    .ensureAlpha()
    .raw()
    .toBuffer({ resolveWithObject: true });

  const { width, height, channels } = info;
  console.log(`Processing ${inputPath} (${width}x${height}, ${channels} channels)...`);

  for (let i = 0; i < data.length; i += channels) {
    const r = data[i];
    const g = data[i + 1];
    const b = data[i + 2];

    const minDiff = Math.min(255 - r, 255 - g, 255 - b);
    const avg = (r + g + b) / 3;

    if (minDiff < 4 && avg > 248) {
      // Pure white -> fully transparent
      data[i + 3] = 0;
    } else if (minDiff < 25 && avg > 230) {
      // Feathered edge with defringe
      const alphaFactor = Math.min(1, Math.max(0, (minDiff - 3) / 22));
      data[i + 3] = Math.round(alphaFactor * 255);

      const leafR = Math.max(0, Math.min(255, Math.round(r * 0.8)));
      const leafG = Math.max(0, Math.min(255, Math.round(g * 0.95)));
      const leafB = Math.max(0, Math.min(255, Math.round(b * 0.75)));
      data[i] = leafR;
      data[i + 1] = leafG;
      data[i + 2] = leafB;
    } else {
      data[i + 3] = 255;
    }
  }

  await sharp(data, {
    raw: {
      width,
      height,
      channels: 4,
    },
  })
    .png({ quality: 90, compressionLevel: 8 })
    .toFile(outputPath);

  console.log(`Saved: ${outputPath}`);
}

async function main() {
  for (const item of items) {
    await processImage(item.input, item.output);
  }
  console.log('All bottom corner foliage processed successfully!');
}

main().catch(err => {
  console.error(err);
  process.exit(1);
});
