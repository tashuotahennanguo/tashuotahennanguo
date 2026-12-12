<#ftl output_format="XML">
<svg width="420" height="160" viewBox="0 0 420 160" fill="none" xmlns="http://www.w3.org/2000/svg" role="img" aria-label="${petName} - Lv.${level} ${statusLabel}">
  <defs>
    <linearGradient id="cardBg" x1="0" y1="0" x2="420" y2="160" gradientUnits="userSpaceOnUse">
      <stop offset="0%" stop-color="${cardBgStart}"/>
      <stop offset="100%" stop-color="${cardBgEnd}"/>
    </linearGradient>
    <radialGradient id="stageGlow" cx="50%" cy="46%" r="55%">
      <stop offset="0%" stop-color="${accentColor}" stop-opacity="${stageGlowOpacity}"/>
      <stop offset="100%" stop-color="${stageGlowEdge}" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="expGrad" x1="0%" y1="0%" x2="100%" y2="0%">
      <stop offset="0%" stop-color="${expGradStart}"/>
      <stop offset="100%" stop-color="${expGradEnd}"/>
    </linearGradient>
    <pattern id="geekGrid" width="16" height="16" patternUnits="userSpaceOnUse">
      <circle cx="2" cy="2" r="0.8" fill="${gridDotColor}" fill-opacity="${gridDotOpacity}"/>
    </pattern>
  </defs>

  <style>
    .font-sans {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC", "Microsoft YaHei", Helvetica, Arial, sans-serif;
    }
    .font-mono {
      font-family: ui-monospace, SFMono-Regular, "SF Mono", Menlo, Consolas, "Liberation Mono", monospace;
    }
    .pixel-art {
      image-rendering: pixelated;
      image-rendering: crisp-edges;
    }
    .pet-float {
      animation: petFloat 2.6s ease-in-out infinite;
    }
    .pet-bounce {
      animation: petBounce 1.4s ease-in-out infinite;
    }
    .pet-tired {
      animation: petTired 3.6s ease-in-out infinite;
    }
    .pet-shake {
      animation: petShake 0.7s ease-in-out infinite;
    }
    .pet-droop {
      animation: petDroop 3.2s ease-in-out infinite;
    }
    .pet-fade {
      animation: petFade 2.8s ease-in-out infinite;
    }
    .shadow-pulse {
      transform-origin: 71px 124px;
      animation: shadowPulse 2.6s ease-in-out infinite;
    }
    .status-pulse {
      animation: statusPulse 1.8s ease-in-out infinite;
    }
    .flame-flicker {
      transform-origin: 71px 50px;
      animation: flameFlicker 0.65s ease-in-out infinite alternate;
    }
    .sparkle {
      animation: sparkleTwinkle 1.6s ease-in-out infinite;
    }
    .sparkle-delay {
      animation: sparkleTwinkle 1.6s ease-in-out 0.8s infinite;
    }
    .float-particle {
      animation: floatUp 2.4s ease-out infinite;
    }
    .float-particle-delay {
      animation: floatUp 2.4s ease-out 1.2s infinite;
    }

    @keyframes petFloat {
      0%, 100% { transform: translateY(0px); }
      50% { transform: translateY(-5px); }
    }
    @keyframes petBounce {
      0%, 100% { transform: translateY(0px); }
      35% { transform: translateY(-7px); }
      65% { transform: translateY(-2px); }
    }
    @keyframes petTired {
      0%, 100% { transform: translateY(1px); }
      50% { transform: translateY(4px); }
    }
    @keyframes petShake {
      0%, 100% { transform: translate(0px, 0px); }
      25% { transform: translate(-2px, -1px); }
      50% { transform: translate(2px, 1px); }
      75% { transform: translate(-1px, 1px); }
    }
    @keyframes petDroop {
      0%, 100% { transform: translateY(0px); }
      50% { transform: translateY(3px); }
    }
    @keyframes petFade {
      0%, 100% { opacity: 0.72; transform: translateX(0px); }
      50% { opacity: 0.42; transform: translateX(-3px); }
    }
    @keyframes shadowPulse {
      0%, 100% { transform: scaleX(1); opacity: 0.45; }
      50% { transform: scaleX(0.84); opacity: 0.25; }
    }
    @keyframes statusPulse {
      0%, 100% { opacity: 1; }
      50% { opacity: 0.45; }
    }
    @keyframes flameFlicker {
      0% { transform: scaleY(0.92) translateY(1px); opacity: 0.88; }
      100% { transform: scaleY(1.08) translateY(-1px); opacity: 1; }
    }
    @keyframes sparkleTwinkle {
      0%, 100% { opacity: 0.2; }
      50% { opacity: 1; }
    }
    @keyframes floatUp {
      0% { transform: translateY(4px); opacity: 0; }
      30% { opacity: 0.9; }
      100% { transform: translateY(-10px); opacity: 0; }
    }
  </style>

  <!-- Outer Card Shell -->
  <rect x="1" y="1" width="418" height="158" rx="14" fill="url(#cardBg)" stroke="${cardBorder}" stroke-width="1.5"/>
  <rect x="2" y="2" width="416" height="156" rx="13" fill="url(#geekGrid)"/>
  <rect x="18" y="1" width="384" height="2" rx="1" fill="${accentColor}" fill-opacity="0.75"/>

  <!-- Left Pet Stage -->
  <rect x="14" y="14" width="114" height="133" rx="10" fill="${stageBg}" stroke="${stageBorder}" stroke-width="1"/>
  <rect x="15" y="15" width="112" height="131" rx="9" fill="url(#stageGlow)"/>

  <!-- Terminal Corner Dots on Stage -->
  <circle cx="24" cy="23" r="2.2" fill="#f85149" fill-opacity="0.8"/>
  <circle cx="32" cy="23" r="2.2" fill="#d29922" fill-opacity="0.8"/>
  <circle cx="40" cy="23" r="2.2" fill="#3fb950" fill-opacity="0.8"/>

  <!-- Ground Shadow -->
  <ellipse cx="71" cy="124" rx="26" ry="5" fill="${shadowColor}" class="shadow-pulse"/>

  <!-- Pet Character (Base64 PNG Sprite or Pixel-Art Vector Fallback) -->
  <g class="${animationClass}">
    <#if hasSprite>
      <image x="39" y="42" width="64" height="64" href="${spriteDataUri}" preserveAspectRatio="xMidYMid meet" class="pixel-art"/>
    <#elseif statusCode == "RUNAWAY">
      <!-- Runaway Ghostly Footprint & Suitcase -->
      <rect x="55" y="54" width="32" height="44" rx="12" fill="none" stroke="#6e7681" stroke-width="2" stroke-dasharray="4 3"/>
      <text x="71" y="81" text-anchor="middle" fill="#8b949e" font-size="18" font-weight="700" class="font-mono">?</text>
      <rect x="85" y="90" width="18" height="14" rx="2" fill="#8b5a2b" stroke="#d29922" stroke-width="1.2"/>
      <rect x="90" y="86" width="8" height="4" fill="none" stroke="#d29922" stroke-width="1.2"/>
    <#elseif evolutionFormCode == "COFFEE_KNIGHT">
      <!-- Pixel Coffee Knight -->
      <rect x="65" y="40" width="12" height="6" fill="#f85149"/>
      <rect x="69" y="36" width="8" height="4" fill="#ffa657"/>
      <rect x="53" y="46" width="36" height="26" rx="4" fill="#c9d1d9" stroke="#8b949e" stroke-width="0.8"/>
      <rect x="57" y="50" width="28" height="18" rx="2" fill="#30363d"/>
      <#if statusCode == "SICK">
        <text x="64" y="63" text-anchor="middle" fill="#f85149" font-size="11" font-weight="700" class="font-mono">x</text>
        <text x="78" y="63" text-anchor="middle" fill="#f85149" font-size="11" font-weight="700" class="font-mono">x</text>
      <#elseif statusCode == "TIRED">
        <rect x="60" y="59" width="7" height="2" fill="#d29922"/>
        <rect x="75" y="59" width="7" height="2" fill="#d29922"/>
      <#else>
        <rect x="61" y="56" width="5" height="6" rx="1" fill="#58a6ff"/>
        <rect x="76" y="56" width="5" height="6" rx="1" fill="#58a6ff"/>
      </#if>
      <rect x="55" y="72" width="32" height="26" rx="3" fill="#8b949e"/>
      <rect x="61" y="76" width="20" height="16" rx="2" fill="#1f6feb"/>
      <rect x="69" y="79" width="4" height="10" fill="#79c0ff"/>
      <rect x="65" y="82" width="12" height="4" fill="#79c0ff"/>
      <rect x="89" y="75" width="14" height="14" rx="2" fill="#f0f6fc" stroke="#8b949e" stroke-width="0.8"/>
      <rect x="91" y="77" width="10" height="4" fill="#6f4e37"/>
      <rect x="103" y="78" width="4" height="8" rx="1" fill="none" stroke="${isLightTheme?then('#59636e', '#f0f6fc')}" stroke-width="2"/>
      <rect x="57" y="98" width="10" height="8" rx="2" fill="#484f58"/>
      <rect x="75" y="98" width="10" height="8" rx="2" fill="#484f58"/>
    <#elseif evolutionFormCode == "DB_CAT">
      <!-- Pixel DB Cat -->
      <ellipse cx="71" cy="43" rx="12" ry="3.5" fill="#79c0ff"/>
      <rect x="59" y="43" width="24" height="8" fill="#1f6feb"/>
      <ellipse cx="71" cy="51" rx="12" ry="3.5" fill="#388bfd"/>
      <polygon points="51,62 56,48 63,58" fill="#ffa657"/>
      <polygon points="91,62 86,48 79,58" fill="#ffa657"/>
      <polygon points="54,60 57,52 61,58" fill="#ffb8c6"/>
      <polygon points="88,60 85,52 81,58" fill="#ffb8c6"/>
      <rect x="51" y="56" width="40" height="32" rx="10" fill="#ffa657"/>
      <rect x="57" y="84" width="28" height="18" rx="6" fill="#f0883e"/>
      <rect x="63" y="86" width="16" height="12" rx="4" fill="#ffe6cc"/>
      <#if statusCode == "SICK">
        <text x="63" y="73" text-anchor="middle" fill="#24292f" font-size="11" font-weight="700" class="font-mono">x</text>
        <text x="79" y="73" text-anchor="middle" fill="#24292f" font-size="11" font-weight="700" class="font-mono">x</text>
      <#elseif statusCode == "TIRED">
        <rect x="59" y="70" width="7" height="2" fill="#24292f"/>
        <rect x="76" y="70" width="7" height="2" fill="#24292f"/>
      <#else>
        <rect x="60" y="67" width="5" height="6" rx="1" fill="#0d1117"/>
        <rect x="77" y="67" width="5" height="6" rx="1" fill="#0d1117"/>
        <rect x="61" y="68" width="2" height="2" fill="#ffffff"/>
        <rect x="78" y="68" width="2" height="2" fill="#ffffff"/>
      </#if>
      <rect x="69" y="74" width="4" height="3" rx="1" fill="#f85149"/>
      <rect x="44" y="72" width="8" height="1.5" fill="#d29922"/>
      <rect x="44" y="76" width="8" height="1.5" fill="#d29922"/>
      <rect x="90" y="72" width="8" height="1.5" fill="#d29922"/>
      <rect x="90" y="76" width="8" height="1.5" fill="#d29922"/>
      <rect x="58" y="100" width="9" height="6" rx="2" fill="#ffe6cc"/>
      <rect x="75" y="100" width="9" height="6" rx="2" fill="#ffe6cc"/>
    <#elseif evolutionFormCode == "DOC_MASTER">
      <!-- Pixel Doc Master (Scholar Owl) -->
      <polygon points="71,36 93,44 71,52 49,44" fill="#8957e5"/>
      <rect x="59" y="47" width="24" height="7" fill="#6e40c9"/>
      <rect x="91" y="44" width="2" height="12" fill="#f2cc60"/>
      <rect x="51" y="53" width="40" height="44" rx="14" fill="#a371f7"/>
      <rect x="59" y="75" width="24" height="20" rx="8" fill="#d2a8ff"/>
      <rect x="56" y="60" width="13" height="11" rx="3" fill="#0d1117" stroke="#f0f6fc" stroke-width="1.8"/>
      <rect x="73" y="60" width="13" height="11" rx="3" fill="#0d1117" stroke="#f0f6fc" stroke-width="1.8"/>
      <rect x="69" y="64" width="4" height="2" fill="#f0f6fc"/>
      <#if statusCode == "SICK">
        <text x="62.5" y="69" text-anchor="middle" fill="#f85149" font-size="9" font-weight="700" class="font-mono">x</text>
        <text x="79.5" y="69" text-anchor="middle" fill="#f85149" font-size="9" font-weight="700" class="font-mono">x</text>
      <#else>
        <rect x="61" y="64" width="4" height="4" rx="1" fill="#79c0ff"/>
        <rect x="78" y="64" width="4" height="4" rx="1" fill="#79c0ff"/>
      </#if>
      <rect x="86" y="72" width="16" height="20" rx="2" fill="#f0f6fc" stroke="#8b949e" stroke-width="0.8"/>
      <text x="94" y="85" text-anchor="middle" fill="#1f6feb" font-size="11" font-weight="700" class="font-mono">#</text>
      <rect x="60" y="97" width="8" height="6" rx="2" fill="#f2cc60"/>
      <rect x="74" y="97" width="8" height="6" rx="2" fill="#f2cc60"/>
    <#else>
      <!-- Default Pixel Coding Egg -->
      <#if isLightTheme>
        <rect x="48" y="47" width="46" height="56" rx="18" fill="#d0d7de" fill-opacity="0.55"/>
      </#if>
      <rect x="59" y="42" width="24" height="6" rx="2" fill="${isLightTheme?then('#ffffff', '#e6edf3')}"/>
      <rect x="53" y="48" width="36" height="8" rx="2" fill="${isLightTheme?then('#ffffff', '#f0f6fc')}"/>
      <rect x="49" y="56" width="44" height="28" rx="6" fill="${isLightTheme?then('#ffffff', '#f0f6fc')}"/>
      <rect x="53" y="84" width="36" height="12" rx="4" fill="#d0d7de"/>
      <rect x="59" y="96" width="24" height="6" rx="3" fill="#afb8c1"/>
      <!-- Code Accent Stripes -->
      <rect x="53" y="50" width="8" height="6" rx="1" fill="#58a6ff" fill-opacity="0.75"/>
      <rect x="82" y="82" width="7" height="6" rx="1" fill="#a371f7" fill-opacity="0.75"/>
      <!-- Cute Face -->
      <#if statusCode == "SICK">
        <text x="63" y="73" text-anchor="middle" fill="#cf222e" font-size="12" font-weight="700" class="font-mono">x</text>
        <text x="79" y="73" text-anchor="middle" fill="#cf222e" font-size="12" font-weight="700" class="font-mono">x</text>
        <path d="M65 81 Q71 77 77 81" stroke="#cf222e" stroke-width="2" fill="none" stroke-linecap="round"/>
      <#elseif statusCode == "TIRED">
        <rect x="59" y="69" width="7" height="2.5" rx="1" fill="#24292f"/>
        <rect x="76" y="69" width="7" height="2.5" rx="1" fill="#24292f"/>
        <rect x="60" y="73" width="5" height="2" rx="1" fill="#8b949e" fill-opacity="0.75"/>
        <rect x="77" y="73" width="5" height="2" rx="1" fill="#8b949e" fill-opacity="0.75"/>
        <rect x="68" y="79" width="6" height="2" rx="1" fill="#57606a"/>
      <#elseif statusCode == "HUNGRY">
        <rect x="60" y="67" width="5" height="6" rx="1" fill="#24292f"/>
        <rect x="77" y="67" width="5" height="6" rx="1" fill="#24292f"/>
        <circle cx="71" cy="80" r="3" fill="none" stroke="#57606a" stroke-width="1.8"/>
      <#elseif statusCode == "HAPPY">
        <path d="M59 71 Q62.5 66 66 71" stroke="#24292f" stroke-width="2.2" fill="none" stroke-linecap="round"/>
        <path d="M76 71 Q79.5 66 83 71" stroke="#24292f" stroke-width="2.2" fill="none" stroke-linecap="round"/>
        <path d="M66 78 Q71 84 76 78" stroke="#24292f" stroke-width="2" fill="none" stroke-linecap="round"/>
        <rect x="54" y="74" width="5" height="3" rx="1.5" fill="#ff7b72" fill-opacity="0.7"/>
        <rect x="83" y="74" width="5" height="3" rx="1.5" fill="#ff7b72" fill-opacity="0.7"/>
      <#else>
        <rect x="60" y="66" width="5" height="7" rx="1.5" fill="#0d1117"/>
        <rect x="77" y="66" width="5" height="7" rx="1.5" fill="#0d1117"/>
        <rect x="61" y="67" width="2" height="2" fill="#ffffff"/>
        <rect x="78" y="67" width="2" height="2" fill="#ffffff"/>
        <rect x="55" y="74" width="4" height="2.5" rx="1" fill="#ff7b72" fill-opacity="0.55"/>
        <rect x="83" y="74" width="4" height="2.5" rx="1" fill="#ff7b72" fill-opacity="0.55"/>
        <path d="M67 79 Q71 82 75 79" stroke="#24292f" stroke-width="1.8" fill="none" stroke-linecap="round"/>
      </#if>
      <!-- Code Tag Emblem on Belly -->
      <text x="71" y="92" text-anchor="middle" fill="#1f6feb" font-size="9" font-weight="700" class="font-mono">{ }</text>
    </#if>
  </g>

  <!-- Status Effect Overlays on Left Stage -->
  <#if statusCode == "SICK">
    <g class="flame-flicker">
      <polygon points="32,110 38,94 43,104 47,96 52,110" fill="#f85149"/>
      <polygon points="36,110 40,100 44,106 48,110" fill="#f2cc60"/>
      <polygon points="90,110 95,95 100,103 104,97 109,110" fill="#f85149"/>
      <polygon points="94,110 98,101 102,107 105,110" fill="#ffa657"/>
    </g>
  <#elseif statusCode == "TIRED">
    <text x="96" y="50" fill="#d29922" font-size="11" font-weight="700" class="font-mono float-particle">z</text>
    <text x="105" y="40" fill="#bf8700" font-size="13" font-weight="700" class="font-mono float-particle-delay">Z</text>
  <#elseif statusCode == "HAPPY">
    <text x="28" y="50" fill="${accentColor}" font-size="12" font-weight="700" class="font-mono sparkle">+</text>
    <text x="104" y="56" fill="#58a6ff" font-size="11" font-weight="700" class="font-mono sparkle-delay">*</text>
    <text x="96" y="40" fill="#d29922" font-size="10" font-weight="700" class="font-mono sparkle">+</text>
  <#elseif statusCode == "HUNGRY">
    <path d="M98 46 Q102 53 98 56 Q94 53 98 46 Z" fill="#58a6ff" class="status-pulse"/>
  </#if>

  <!-- Stage Footer Label -->
  <text x="71" y="140" text-anchor="middle" fill="${stageFooterColor}" font-size="9" class="font-mono">CODING PET</text>

  <!-- Right Top: Pet Name, Level & Evolution Form -->
  <text x="142" y="30" fill="${titleColor}" font-size="15.5" font-weight="700" class="font-sans">${petName}</text>

  <rect x="282" y="15" width="48" height="20" rx="10" fill="${lvBg}" stroke="${lvBorder}" stroke-width="1"/>
  <text x="306" y="28.5" text-anchor="middle" fill="${lvText}" font-size="10.5" font-weight="700" class="font-mono">Lv.${level}</text>

  <rect x="335" y="15" width="71" height="20" rx="10" fill="${formBg}" stroke="${formBorder}" stroke-width="1"/>
  <text x="370.5" y="28.5" text-anchor="middle" fill="${formText}" font-size="10" font-weight="600" class="font-sans">${evolutionFormLabel}</text>

  <line x1="142" y1="40" x2="406" y2="40" stroke="${dividerColor}" stroke-width="1"/>

  <!-- Right Middle: Progress Bars -->
  <!-- Hunger -->
  <text x="142" y="55" fill="${statLabelColor}" font-size="10.5" font-weight="600" class="font-sans">饱食度</text>
  <rect x="188" y="47.5" width="${barMaxWidth}" height="7.5" rx="3.75" fill="${statTrackBg}"/>
  <#if hungerBarWidth gt 0>
    <rect x="188" y="47.5" width="${hungerBarWidth}" height="7.5" rx="3.75" fill="${hungerBarColor}"/>
  </#if>
  <text x="406" y="55" text-anchor="end" fill="${statValueColor}" font-size="10" class="font-mono">${hunger}/100</text>

  <!-- Health -->
  <text x="142" y="72" fill="${statLabelColor}" font-size="10.5" font-weight="600" class="font-sans">健康值</text>
  <rect x="188" y="64.5" width="${barMaxWidth}" height="7.5" rx="3.75" fill="${statTrackBg}"/>
  <#if healthBarWidth gt 0>
    <rect x="188" y="64.5" width="${healthBarWidth}" height="7.5" rx="3.75" fill="${healthBarColor}"/>
  </#if>
  <text x="406" y="72" text-anchor="end" fill="${statValueColor}" font-size="10" class="font-mono">${health}/100</text>

  <!-- Experience -->
  <text x="142" y="89" fill="${statLabelColor}" font-size="10.5" font-weight="600" class="font-sans">经验值</text>
  <rect x="188" y="81.5" width="${barMaxWidth}" height="7.5" rx="3.75" fill="${statTrackBg}"/>
  <#if expBarWidth gt 0>
    <rect x="188" y="81.5" width="${expBarWidth}" height="7.5" rx="3.75" fill="url(#expGrad)"/>
  </#if>
  <text x="406" y="89" text-anchor="end" fill="${statValueColor}" font-size="10" class="font-mono">${exp}/${nextLevelExp}</text>

  <!-- Right Bottom: Status Badge & Speech Bubble -->
  <rect x="142" y="97" width="96" height="19" rx="9.5" fill="${badgeBgColor}" stroke="${badgeBorderColor}" stroke-width="1"/>
  <circle cx="152" cy="106.5" r="3" fill="${accentColor}" class="status-pulse"/>
  <text x="160" y="110" fill="${accentColor}" font-size="10" font-weight="600" class="font-sans">${statusIcon} ${statusLabel}</text>

  <text x="406" y="110" text-anchor="end" fill="${usernameColor}" font-size="9.5" class="font-mono">@${username}</text>

  <!-- Speech Bubble with Left Tail -->
  <path d="M142 129 L136 134 L142 139 Z" fill="${bubbleBg}" stroke="${bubbleBorder}" stroke-width="1"/>
  <rect x="142" y="121" width="264" height="26" rx="7" fill="${bubbleBg}" stroke="${bubbleBorder}" stroke-width="1"/>
  <line x1="142" y1="130" x2="142" y2="138" stroke="${bubbleBg}" stroke-width="2"/>
  <text x="152" y="137.5" fill="${bubbleTextColor}" font-size="10.5" class="font-sans">${bubbleText}</text>
</svg>
