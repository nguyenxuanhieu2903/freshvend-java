import React from 'react';
import { ChevronRight, Sparkles, ShoppingBag } from 'lucide-react';

interface HeroBannerProps {
  onStartOrder?: () => void;
  machineImageSrc?: string;
}

export const HeroBanner: React.FC<HeroBannerProps> = ({
  onStartOrder,
  machineImageSrc = '/images/freshvend-machine-3d.png',
}) => {
  const handleScrollToCatalog = () => {
    if (onStartOrder) {
      onStartOrder();
    } else {
      const catalogEl = document.getElementById('catalog-container');
      if (catalogEl) {
        catalogEl.scrollIntoView({ behavior: 'smooth' });
      }
    }
  };

  return (
    <section
      aria-label="FreshVend Smart Vending Hero"
      className="relative w-full pt-2 sm:pt-4 lg:pt-6 pb-20 sm:pb-24 lg:pb-28 xl:pb-32 select-none"
    >
      <div className="grid grid-cols-1 md:grid-cols-12 gap-8 lg:gap-10 items-center">
        {/* Left column: Text & CTA Button directly on top of 3D Sylva Background — enlarged scale per user request */}
        <div className="md:col-span-6 lg:col-span-6 xl:col-span-6 flex flex-col items-start gap-4.5 sm:gap-5 lg:gap-6 z-20 pb-4 sm:pb-6 lg:pb-8">
          {/* Top tag: VENDING MACHINE • SMART ORDER */}
          <div className="inline-flex items-center gap-2.5 px-4 py-2 rounded-full bg-black/40 backdrop-blur-md border border-white/20 text-xs sm:text-sm md:text-base font-extrabold tracking-wider uppercase shadow-lg">
            <Sparkles className="w-4.5 h-4.5 text-brand-accent animate-pulse" />
            <span className="font-mono text-emerald-400">VENDING MACHINE</span>
            <span className="text-white/40">•</span>
            <span className="text-brand-accent">SMART ORDER</span>
          </div>

          {/* Headline: Đặt hàng nhanh chóng / Chạm là có ngay! with Radiant Glow — Enlarged */}
          <div className="relative">
            {/* Ambient emerald bioluminescent backlight */}
            <div
              aria-hidden="true"
              className="absolute -inset-x-8 -inset-y-4 bg-emerald-500/20 blur-3xl rounded-full pointer-events-none -z-10"
            />
            <h1 className="text-3xl sm:text-4xl md:text-5xl lg:text-[54px] xl:text-[62px] font-black leading-[1.2] sm:leading-[1.22] tracking-tight select-none">
              <span className="text-white drop-shadow-[0_0_16px_rgba(255,255,255,0.75)] drop-shadow-[0_0_32px_rgba(74,222,128,0.4)]">
                Đặt hàng nhanh chóng
              </span>
              <span className="block mt-1.5 sm:mt-2">
                <span className="text-[#4ade80] inline-block drop-shadow-[0_0_18px_rgba(74,222,128,0.9)] drop-shadow-[0_0_36px_rgba(34,197,94,0.6)]">
                  Chạm
                </span>{' '}
                <span className="text-white drop-shadow-[0_0_16px_rgba(255,255,255,0.75)] drop-shadow-[0_0_32px_rgba(74,222,128,0.4)]">
                  là có ngay!
                </span>
              </span>
            </h1>
          </div>

          {/* Subtitle — Enlarged */}
          <p className="text-base sm:text-lg lg:text-xl text-white/95 font-medium max-w-lg leading-relaxed drop-shadow-[0_2px_10px_rgba(0,0,0,0.85)]">
            Trải nghiệm mua sắm tiện lợi, hiện đại
            <br />
            cùng FreshVend
          </p>

          {/* CTA Button: Bắt đầu đặt hàng > — Enlarged */}
          <button
            type="button"
            onClick={handleScrollToCatalog}
            aria-label="Bắt đầu đặt hàng"
            className="mt-1.5 sm:mt-2 inline-flex items-center gap-3 px-8 py-3.5 sm:px-9 sm:py-4 lg:px-10 lg:py-4.5 rounded-full bg-gradient-to-r from-[#22C55E] to-[#16a34a] hover:from-[#16a34a] hover:to-[#15803d] active:scale-95 text-white font-extrabold text-base sm:text-lg lg:text-xl shadow-[0_8px_24px_rgba(34,197,94,0.45),0_0_16px_rgba(74,222,128,0.3)] hover:shadow-[0_10px_28px_rgba(34,197,94,0.6),0_0_22px_rgba(74,222,128,0.45)] transition-all duration-200 cursor-pointer border border-white/30 group"
          >
            <ShoppingBag className="w-5 h-5 sm:w-6 sm:h-6 text-white shrink-0 group-hover:scale-110 transition-transform" />
            <span>Bắt đầu đặt hàng</span>
            <ChevronRight className="w-6 h-6 transition-transform duration-200 group-hover:translate-x-1" />
          </button>
        </div>

        {/* Right column: 3D Vending Machine grounded towards catalog — Enlarged scale & feet tucked behind catalog card */}
        <div className="md:col-span-6 lg:col-span-6 xl:col-span-6 flex items-center justify-center md:justify-end lg:justify-center relative translate-y-16 sm:translate-y-24 lg:translate-y-32 xl:translate-y-36">
          <div className="relative group w-full max-w-[540px] sm:max-w-[640px] lg:max-w-[740px] xl:max-w-[800px] flex items-center justify-center">
            {/* Ambient neon green energy glow behind machine */}
            <div
              aria-hidden="true"
              className="absolute inset-0 m-auto w-80 h-80 sm:w-[420px] sm:h-[420px] lg:w-[520px] lg:h-[520px] rounded-full border border-[#D8F36A]/40 bg-[#D8F36A]/15 blur-3xl animate-pulse pointer-events-none"
            />
            {/* High-res transparent 3D Machine Image provided by user */}
            <img
              src={machineImageSrc}
              alt="FreshVend Smart Vending Machine 3D"
              className="relative z-10 w-full h-auto object-contain filter drop-shadow-[0_20px_40px_rgba(0,0,0,0.65)] scale-[1.12] sm:scale-[1.18] lg:scale-[1.24] transition-transform duration-500 group-hover:scale-[1.28]"
            />
          </div>
        </div>
      </div>
    </section>
  );
};
