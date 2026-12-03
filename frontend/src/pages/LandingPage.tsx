import React, { useEffect, useRef, useState } from 'react';
import { Sparkles, ShoppingBag, ArrowRight, ShieldCheck, RotateCcw } from 'lucide-react';
import { getMachine } from '../services/api';
import type { MachineResponse } from '../types/machine';

export interface LandingPageProps {
  machineId: string;
  onStartShopping: () => void;
}

export const LandingPage: React.FC<LandingPageProps> = ({
  machineId,
  onStartShopping,
}) => {
  const [machine, setMachine] = useState<MachineResponse | null>(null);
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let mounted = true;
    getMachine(machineId)
      .then((data) => { if (mounted) setMachine(data); })
      .catch(() => {
        if (mounted) setMachine({ machineId, name: 'Máy bán hàng tầng 1', status: 'ACTIVE', message: null });
      });
    return () => { mounted = false; };
  }, [machineId]);

  // ===== INTERACTIVE MOUSE / TOUCH PARALLAX (BUTTERY 60FPS WITH INERTIA) =====
  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    let animId: number;
    let targetX = 0;
    let targetY = 0;
    let currentX = 0;
    let currentY = 0;

    const onMouseMove = (e: MouseEvent) => {
      const rect = container.getBoundingClientRect();
      const x = ((e.clientX - rect.left) / rect.width - 0.5) * 2;
      const y = ((e.clientY - rect.top) / rect.height - 0.5) * 2;
      targetX = Math.max(-1, Math.min(1, x));
      targetY = Math.max(-1, Math.min(1, y));

      container.style.setProperty('--cursor-x', `${e.clientX - rect.left}px`);
      container.style.setProperty('--cursor-y', `${e.clientY - rect.top}px`);
      container.style.setProperty('--cursor-opacity', '0.75');
    };

    const onMouseLeave = () => {
      targetX = 0;
      targetY = 0;
      container.style.setProperty('--cursor-opacity', '0');
    };

    const onTouchMove = (e: TouchEvent) => {
      if (e.touches.length > 0) {
        const touch = e.touches[0];
        const rect = container.getBoundingClientRect();
        const x = ((touch.clientX - rect.left) / rect.width - 0.5) * 2;
        const y = ((touch.clientY - rect.top) / rect.height - 0.5) * 2;
        targetX = Math.max(-1, Math.min(1, x));
        targetY = Math.max(-1, Math.min(1, y));
      }
    };

    const onTouchEnd = () => {
      targetX = 0;
      targetY = 0;
    };

    const updateLoop = () => {
      currentX += (targetX - currentX) * 0.06;
      currentY += (targetY - currentY) * 0.06;

      container.style.setProperty('--mouse-x', currentX.toFixed(4));
      container.style.setProperty('--mouse-y', currentY.toFixed(4));

      animId = requestAnimationFrame(updateLoop);
    };

    window.addEventListener('mousemove', onMouseMove, { passive: true });
    document.addEventListener('mouseleave', onMouseLeave);
    window.addEventListener('touchmove', onTouchMove, { passive: true });
    window.addEventListener('touchend', onTouchEnd);
    animId = requestAnimationFrame(updateLoop);

    return () => {
      window.removeEventListener('mousemove', onMouseMove);
      document.removeEventListener('mouseleave', onMouseLeave);
      window.removeEventListener('touchmove', onTouchMove);
      window.removeEventListener('touchend', onTouchEnd);
      cancelAnimationFrame(animId);
    };
  }, []);

  return (
    <div
      ref={containerRef}
      className="relative w-full h-screen min-h-[660px] max-h-[1440px] overflow-hidden bg-[#dfe3e0] selection:bg-[#43a047] selection:text-white font-noto"
      style={{ perspective: '1200px', fontFamily: "'Noto Sans', 'Noto Sans Vietnamese', sans-serif" }}
    >

      {/* ===== 1. FULL-SCREEN BACKGROUND IMAGE ===== */}
      <img
        src="/images/landing/background.png"
        alt=""
        aria-hidden="true"
        className="absolute inset-0 w-full h-full object-cover z-0 pointer-events-none"
      />

      {/* ===== 2. SOFT MIST & ATMOSPHERE GLOW ===== */}
      <div
        aria-hidden="true"
        className="absolute inset-0 z-[1] pointer-events-none"
        style={{
          background: `
            radial-gradient(ellipse 90% 55% at 50% 100%, rgba(223,227,224,0.92) 0%, transparent 65%),
            linear-gradient(to bottom, transparent 35%, rgba(223,227,224,0.5) 100%)
          `,
        }}
      />

      {/* ===== 2B. DEEPER DARK ATMOSPHERIC BACKDROP FOR HERO ZONE ===== */}
      <div
        aria-hidden="true"
        className="absolute top-0 inset-x-0 h-[60%] z-[1] pointer-events-none"
        style={{
          background: `
            radial-gradient(ellipse 88% 70% at 50% 36%, rgba(4, 16, 10, 0.78) 0%, rgba(4, 16, 10, 0.60) 45%, rgba(4, 16, 10, 0.20) 78%, transparent 100%),
            linear-gradient(to bottom, rgba(4, 15, 9, 0.70) 0%, rgba(4, 15, 9, 0.50) 40%, rgba(4, 15, 9, 0.12) 80%, transparent 100%)
          `,
        }}
      />

      {/* ===== 2B. INTERACTIVE BIOLUMINESCENT CURSOR GLOW ===== */}
      <div
        aria-hidden="true"
        className="absolute pointer-events-none z-[1] w-[460px] h-[460px] rounded-full blur-[80px] transition-opacity duration-500 will-change-transform hidden md:block"
        style={{
          background: 'radial-gradient(circle, rgba(198, 243, 92, 0.28) 0%, rgba(34, 197, 94, 0.1) 45%, transparent 70%)',
          left: 0,
          top: 0,
          transform: 'translate3d(calc(var(--cursor-x, -600px) - 230px), calc(var(--cursor-y, -600px) - 230px), 0)',
          opacity: 'var(--cursor-opacity, 0)',
        }}
      />

      {/* ===== 3. FLOATING ARCHIPELAGO BEHIND (5hondaophiasau.png) ===== */}
      {/* Dynamic Mouse Parallax + Lively Float Animation */}
      <div
        className="absolute top-[2%] sm:top-[3%] md:top-[4%] left-1/2 w-[98vw] sm:w-[92vw] md:w-[84vw] lg:w-[78vw] max-w-[1300px] z-[2] pointer-events-none opacity-80 will-change-transform"
        style={{
          transform: 'translate3d(calc(-50% + var(--mouse-x, 0) * 32px), calc(var(--mouse-y, 0) * 20px), 0)',
        }}
      >
        <div className="w-full h-auto animate-float-slow">
          <img
            src="/images/landing/5hondaophiasau.png"
            alt=""
            aria-hidden="true"
            className="w-full h-auto object-contain drop-shadow-[0_16px_32px_rgba(16,41,26,0.14)]"
          />
        </div>
      </div>

      {/* ===== 4. MAIN FLOATING MOSS ISLAND (Honlondaoogiua.png) ===== */}
      {/* 3D Depth Mouse Parallax + 3D Tilt Perspective + Enhanced Bobbing Sway */}
      <div
        className="absolute bottom-[-16%] sm:bottom-[-13%] md:bottom-[-10%] lg:bottom-[-8%] left-1/2 w-[76vw] sm:w-[58vw] md:w-[48vw] lg:w-[40vw] max-w-[560px] lg:max-w-[600px] z-[3] pointer-events-none will-change-transform"
        style={{
          transform: 'translate3d(calc(-50% + var(--mouse-x, 0) * -26px), calc(var(--mouse-y, 0) * -18px), 0) rotateY(calc(var(--mouse-x, 0) * 4deg)) rotateX(calc(var(--mouse-y, 0) * -3deg))',
          transformStyle: 'preserve-3d',
        }}
      >
        <div className="w-full h-auto animate-float-main">
          <img
            src="/images/landing/Honlondaoogiua.png"
            alt="Hòn đảo rêu FreshVend"
            className="w-full h-auto object-contain drop-shadow-[0_24px_48px_rgba(16,41,26,0.26)]"
          />
        </div>
      </div>

      {/* ===== 5. BOTANICAL CANOPY OVERLAY (4 CORNER FRAMING WITH MOUSE REACTIVITY) ===== */}
      {/* Upper-left lush wild ferns & mossy tendrils */}
      <div
        className="absolute -top-3 sm:-top-5 -left-4 sm:-left-6 w-[32vw] sm:w-[24vw] md:w-[18vw] lg:w-[15vw] max-w-[300px] z-[4] pointer-events-none select-none will-change-transform"
        style={{
          transform: 'translate3d(calc(var(--mouse-x, 0) * -14px), calc(var(--mouse-y, 0) * -10px), 0)',
        }}
      >
        <div className="w-full h-auto origin-top-left animate-foliage-left">
          <img
            src="/images/landing/foliage_left.png"
            alt=""
            aria-hidden="true"
            className="w-full h-auto object-contain drop-shadow-[0_18px_32px_rgba(16,41,26,0.18)]"
          />
        </div>
      </div>

      {/* Upper-right cascading eucalyptus branches & ferns */}
      <div
        className="absolute -top-3 sm:-top-5 -right-4 sm:-right-6 w-[32vw] sm:w-[24vw] md:w-[18vw] lg:w-[15vw] max-w-[300px] z-[4] pointer-events-none select-none will-change-transform"
        style={{
          transform: 'translate3d(calc(var(--mouse-x, 0) * -14px), calc(var(--mouse-y, 0) * -10px), 0)',
        }}
      >
        <div className="w-full h-auto origin-top-right animate-foliage-right">
          <img
            src="/images/landing/foliage_right.png"
            alt=""
            aria-hidden="true"
            className="w-full h-auto object-contain drop-shadow-[0_18px_32px_rgba(16,41,26,0.18)]"
          />
        </div>
      </div>

      {/* Lower-left wild tropical monstera & ferns */}
      <div
        className="absolute -bottom-3 sm:-bottom-5 md:-bottom-6 -left-3 sm:-left-5 md:-left-6 w-[28vw] sm:w-[22vw] md:w-[18vw] lg:w-[15vw] max-w-[270px] z-[4] pointer-events-none select-none will-change-transform"
        style={{
          transform: 'translate3d(calc(var(--mouse-x, 0) * -12px), calc(var(--mouse-y, 0) * -8px), 0)',
        }}
      >
        <div className="w-full h-auto origin-bottom-left animate-foliage-bottom-left">
          <img
            src="/images/landing/foliage_bottom_left.png"
            alt=""
            aria-hidden="true"
            className="w-full h-auto object-contain drop-shadow-[0_-12px_28px_rgba(16,41,26,0.22)]"
          />
        </div>
      </div>

      {/* Lower-right eucalyptus shoots & moss mound */}
      <div
        className="absolute -bottom-3 sm:-bottom-5 md:-bottom-6 -right-3 sm:-right-5 md:-right-6 w-[28vw] sm:w-[22vw] md:w-[18vw] lg:w-[15vw] max-w-[270px] z-[4] pointer-events-none select-none will-change-transform"
        style={{
          transform: 'translate3d(calc(var(--mouse-x, 0) * -12px), calc(var(--mouse-y, 0) * -8px), 0)',
        }}
      >
        <div className="w-full h-auto origin-bottom-right animate-foliage-bottom-right">
          <img
            src="/images/landing/foliage_bottom_right.png"
            alt=""
            aria-hidden="true"
            className="w-full h-auto object-contain drop-shadow-[0_-12px_28px_rgba(16,41,26,0.22)]"
          />
        </div>
      </div>

      {/* ===== 6. AMBIENT LIVING BOTANICAL MOTES (LIVELY SPORES) ===== */}
      <div className="absolute left-[3%] sm:left-[5%] top-[42%] z-[2] pointer-events-none animate-spore-1 hidden sm:flex items-center gap-1.5 opacity-85">
        <span className="w-2.5 h-2.5 rounded-full bg-[#c6f35c] blur-[0.5px] shadow-[0_0_12px_rgba(198,243,92,0.9)]" />
        <span className="w-1.5 h-1.5 rounded-full bg-emerald-600/70" />
      </div>

      <div className="absolute left-[6%] sm:left-[8%] top-[60%] z-[2] pointer-events-none animate-spore-2 hidden md:flex items-center gap-1.5 opacity-75">
        <span className="w-2 h-2 rounded-full bg-[#c6f35c] blur-[0.5px] shadow-[0_0_10px_rgba(198,243,92,0.8)]" />
      </div>

      <div className="absolute right-[4%] sm:right-[6%] top-[38%] z-[2] pointer-events-none animate-spore-2 hidden sm:flex items-center gap-1.5 opacity-85">
        <span className="w-1.5 h-1.5 rounded-full bg-emerald-500/70" />
        <span className="w-2.5 h-2.5 rounded-full bg-[#c6f35c] blur-[0.5px] shadow-[0_0_12px_rgba(198,243,92,0.9)]" />
      </div>

      <div className="absolute right-[6%] sm:right-[8%] top-[56%] z-[2] pointer-events-none animate-spore-1 hidden md:flex items-center gap-1.5 opacity-75">
        <span className="w-2 h-2 rounded-full bg-emerald-400 blur-[0.5px] shadow-[0_0_10px_rgba(52,211,153,0.8)]" />
      </div>

      {/* ===== 7. UI CONTENT LAYER ===== */}
      <div className="relative z-[10] flex flex-col justify-between h-full w-full px-4 sm:px-8 md:px-12 py-4 sm:py-5">

        {/* — TOP: Sleek Brand Navbar — */}
        <header className="w-full max-w-7xl mx-auto flex items-center justify-between px-2 sm:px-6">
          {/* Logo FreshVend */}
          <div className="flex items-center gap-2.5 sm:gap-3">
            <div className="w-8 h-8 sm:w-9 sm:h-9 rounded-xl bg-white/70 backdrop-blur-md p-1.5 shadow-sm border border-white/60 flex items-center justify-center">
              <svg viewBox="0 0 32 32" className="w-full h-full text-[#10291a]" aria-hidden="true">
                <path d="M16 2l12 7v14l-12 7-12-7V9z" fill="currentColor" />
                <path d="M16 8c-4 4-5 9-1 16 1-5 4-9 8-11-3 0-5 1-7 3 0-3 0-5 0-8z" fill="#c6f35c" />
              </svg>
            </div>
            <div>
              <div className="font-noto font-bold text-lg sm:text-xl tracking-tight text-white leading-none drop-shadow-[0_1px_4px_rgba(0,0,0,0.6)]">
                FreshVend
              </div>
              <div className="font-noto text-[8px] sm:text-[9.5px] font-semibold tracking-[0.16em] uppercase text-emerald-200/90 mt-0.5 drop-shadow-sm">
                Smart Vending
              </div>
            </div>
          </div>

          {/* Machine Badge */}
          <div className="flex items-center gap-2 px-3.5 py-1.5 rounded-full bg-white/85 backdrop-blur-md border border-[#10291a]/15 shadow-[0_2px_12px_rgba(0,0,0,0.12)]">
            <span className={`w-2 h-2 rounded-full shrink-0 ${machine?.status === 'ACTIVE' ? 'bg-emerald-500 animate-pulse' : 'bg-gray-400'}`} />
            <span className="font-mono text-[11px] sm:text-xs font-bold text-[#10291a] tracking-wider">{machineId}</span>
            <span className="hidden sm:inline text-[10.5px] font-noto text-[#2c4434]/90 font-medium">
              • {machine?.status === 'ACTIVE' ? 'Sẵn sàng' : 'Bảo trì'}
            </span>
          </div>
        </header>

        {/* — HERO CENTER: Balanced, Luminous Sky Placement — */}
        <div className="w-full max-w-3xl mx-auto flex flex-col items-center text-center mt-1 sm:mt-2.5 mb-auto gap-2.5 sm:gap-3.5">
          {/* Chip tag */}
          <div className="inline-flex items-center gap-1.5 px-3.5 py-1 rounded-full bg-[#c6f35c] text-[#10291a] font-noto text-[10px] sm:text-[11px] font-bold tracking-[0.12em] uppercase shadow-[0_2px_10px_rgba(198,243,92,0.35)] border border-[#a9dd3a]">
            <Sparkles className="w-3 h-3 text-[#10291a]" aria-hidden="true" />
            <span>Máy bán hàng tự động thông minh</span>
          </div>

          {/* Headline with luminous botanical glow */}
          <div className="relative">
            {/* Soft bioluminescent aura backdrop */}
            <div
              aria-hidden="true"
              className="absolute -inset-x-12 -inset-y-4 bg-emerald-500/20 blur-2xl rounded-full pointer-events-none -z-10"
            />

            <h1
              className="relative font-noto font-extrabold text-3xl sm:text-4xl md:text-5xl lg:text-[50px] xl:text-[54px] tracking-tight leading-[1.1] select-none"
              style={{ fontFamily: "'Noto Sans', 'Noto Sans Vietnamese', sans-serif" }}
            >
              <span className="text-white drop-shadow-[0_0_14px_rgba(255,255,255,0.7)] drop-shadow-[0_0_28px_rgba(74,222,128,0.35)]">
                Vending Machine{' '}
              </span>
              <span className="text-[#4ade80] drop-shadow-[0_0_14px_rgba(74,222,128,0.85)] drop-shadow-[0_0_32px_rgba(34,197,94,0.55)]">
                Prototype
              </span>
            </h1>
          </div>

          {/* Subtitle: High contrast and legible */}
          <p className="font-noto text-xs sm:text-sm md:text-[14.5px] text-emerald-50/95 font-normal max-w-md sm:max-w-xl leading-relaxed drop-shadow-[0_1px_3px_rgba(0,0,0,0.65)]">
            Quét mã QR — Chọn sản phẩm — Thanh toán chuyển khoản
            <br className="hidden sm:block" />
            Nhận hàng tức thì. Không cần tiền mặt, không cần ứng dụng.
          </p>

          {/* ===== PRIMARY CTA BUTTON ===== */}
          <button
            type="button"
            onClick={onStartShopping}
            className="group mt-1 inline-flex items-center gap-3 px-8 sm:px-10 py-3 sm:py-3.5 rounded-full
              bg-[#10291a] hover:bg-[#183a25] active:scale-[0.98]
              text-white shadow-[0_10px_28px_rgba(16,41,26,0.6),0_0_18px_rgba(74,222,128,0.22)] hover:shadow-[0_14px_36px_rgba(74,222,128,0.4)]
              transition-all duration-300 cursor-pointer border border-[#4ade80]/40"
          >
            <ShoppingBag className="w-4 h-4 sm:w-5 sm:h-5 text-[#c6f35c] group-hover:scale-110 transition-transform shrink-0" aria-hidden="true" />
            <span className="font-noto text-sm sm:text-base md:text-lg font-bold tracking-wide">
              BẮT ĐẦU MUA HÀNG NGAY
            </span>
            <span className="w-5.5 h-5.5 rounded-full bg-[#c6f35c] text-[#10291a] flex items-center justify-center font-bold text-xs
              transition-transform duration-300 group-hover:translate-x-1 shrink-0 shadow-sm p-1">
              <ArrowRight className="w-3.5 h-3.5" aria-hidden="true" />
            </span>
          </button>

          {/* Trust line: Crisp moss tones with clean SVG icons */}
          <div className="flex flex-wrap items-center justify-center gap-2 sm:gap-3 text-[10px] sm:text-[11px] md:text-[11.5px] text-emerald-100/95 font-noto drop-shadow-[0_1px_2px_rgba(0,0,0,0.65)] mt-0.5">
            <span className="inline-flex items-center gap-1.5">
              <ShieldCheck className="w-3.5 h-3.5 text-[#c6f35c] shrink-0" aria-hidden="true" />
              <span>Thanh toán an toàn qua VietQR</span>
            </span>
            <span className="text-emerald-300/60">•</span>
            <span className="inline-flex items-center gap-1.5">
              <RotateCcw className="w-3 h-3 text-[#c6f35c] shrink-0" aria-hidden="true" />
              <span>Hoàn tiền nếu kẹt hàng</span>
            </span>
          </div>
        </div>

        {/* — BOTTOM: Refined Ambient Footer — */}
        <footer className="w-full max-w-7xl mx-auto flex flex-col sm:flex-row items-center justify-between gap-1.5 text-[10px] sm:text-[11px] font-noto text-[#2c4434]/80 pt-2 px-2 sm:px-6 border-t border-[#10291a]/5">
          <div className="flex items-center gap-2">
            <span className="font-bold text-[#10291a]/85">FreshVend Prototype</span>
            <span>•</span>
            <span>ESP32 + Spring Boot + React 19</span>
          </div>
          <div className="flex items-center gap-3">
            <a href="/admin" className="font-bold text-[#10291a]/80 hover:text-[#10291a] hover:underline transition-colors">
              Quản trị
            </a>
            <span>•</span>
            <span>Hỗ trợ: 1900 8888</span>
          </div>
        </footer>
      </div>
    </div>
  );
};
