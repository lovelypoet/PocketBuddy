export function PocketFrogLogo({ size = 40, rounded = true }: { size?: number; rounded?: boolean }) {
  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="16 16 76 76"
      width={size}
      height={size}
      aria-hidden="true"
      className={rounded ? 'rounded-2xl shrink-0' : 'shrink-0'}
    >
      <rect x="16" y="16" width="76" height="76" rx={rounded ? 18 : 0} fill="#1F4E3D" />
      <path fill="#255B47" d="M16,68 C38,58 72,82 92,64 L92,92 L16,92 Z" />
      <g transform="translate(54,56) scale(0.275) translate(-180,-196)">
        <path fill="#45C486" d="M120,76 A46,46 0 1,0 120,168 A46,46 0 1,0 120,76 Z" />
        <path fill="#45C486" d="M240,76 A46,46 0 1,0 240,168 A46,46 0 1,0 240,76 Z" />
        <path fill="#45C486" d="M68,214 C68,140 116,106 180,106 C244,106 292,140 292,214 C292,276 248,308 180,308 C112,308 68,276 68,214 Z" />
        <path fill="#68DCA1" fillOpacity="0.45" d="M128,132 A52,14 0 1,0 232,132 A52,14 0 1,0 128,132 Z" />
        <path fill="#EDF8F2" d="M110,248 A70,48 0 1,0 250,248 A70,48 0 1,0 110,248 Z" />
        <path fill="#F7C644" d="M180,214 A24,24 0 1,0 180,262 A24,24 0 1,0 180,214 Z" />
        <path fill="none" stroke="#9A6608" strokeWidth="4.2" strokeLinecap="round" d="M180,224 L180,250" />
        <path fill="none" stroke="#9A6608" strokeWidth="4.2" strokeLinecap="round" strokeLinejoin="round" d="M186,230 C185,225 174,225 174,232 C174,238 187,236 187,242 C187,248 175,248 173,243" />
        <path fill="#1F4E3D" d="M140,248 Q180,255 220,248 L220,254 C220,278 205,292 180,292 C155,292 140,278 140,254 Z" />
        <path fill="#FFFFFF" d="M120,93 A31,31 0 1,0 120,155 A31,31 0 1,0 120,93 Z" />
        <path fill="#152E24" d="M125,108 A18,18 0 1,0 125,144 A18,18 0 1,0 125,108 Z" />
        <path fill="#FFFFFF" d="M132,111 A7,7 0 1,0 132,125 A7,7 0 1,0 132,111 Z" />
        <path fill="#FFFFFF" d="M240,93 A31,31 0 1,0 240,155 A31,31 0 1,0 240,93 Z" />
        <path fill="#152E24" d="M235,108 A18,18 0 1,0 235,144 A18,18 0 1,0 235,108 Z" />
        <path fill="#FFFFFF" d="M242,111 A7,7 0 1,0 242,125 A7,7 0 1,0 242,111 Z" />
        <path fill="#FCA997" fillOpacity="0.75" d="M88,180 A16,10 0 1,0 120,180 A16,10 0 1,0 88,180 Z" />
        <path fill="#FCA997" fillOpacity="0.75" d="M240,180 A16,10 0 1,0 272,180 A16,10 0 1,0 240,180 Z" />
        <path fill="#194333" d="M146,180 Q180,194 214,180 C211,208 149,208 146,180 Z" />
        <path fill="#F27B6D" d="M161,198 Q180,189 199,198 Q180,208 161,198 Z" />
      </g>
    </svg>
  )
}
