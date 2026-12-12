<template>
  <svg class="task-stack" viewBox="0 0 460 310" fill="none" aria-hidden="true">
    <defs>
      <pattern id="grid" width="14" height="14" patternUnits="userSpaceOnUse">
        <rect width="1.5" height="1.5" fill="currentColor" />
      </pattern>
      <pattern id="hatch" width="4" height="4" patternUnits="userSpaceOnUse">
        <path d="M-1 1 1-1M0 4 4 0M3 5 5 3" stroke="currentColor" stroke-width=".75" />
      </pattern>
      <g id="sheet" stroke="currentColor" stroke-linejoin="round" stroke-width="1.5">
        <path d="M49 103v8l223 82 139-71v-8" fill="var(--paper)" />
        <path d="m49 103 223 82v8L49 111Z" fill="url(#hatch)" />
        <path d="m272 185 139-71v8l-139 71Z" fill="currentColor" />
        <path d="M49 103 188 32l223 82-139 71Z" fill="var(--paper)" />
      </g>
    </defs>
    <rect x="1" y="1" width="458" height="308" fill="url(#grid)" opacity=".21" />
    <path d="M49 48v208m139-241v132m223-82v198M272 152v151" stroke="currentColor" stroke-dasharray="3 5" opacity=".5" />
    <path d="M44 48h10m-5-5v10m357 210h10m-5-5v10M183 15h10m-5-5v10m79 278h10m-5-5v10" stroke="currentColor" />
    <use href="#sheet" y="88" />
    <use href="#sheet" y="44" />
    <use href="#sheet" />
    <!-- Project the checkbox and its label onto the same plane as the top sheet. -->
    <g transform="matrix(1 .368 -1 .51 188 32)">
      <rect x="33" y="44" width="51" height="51" fill="currentColor" />
      <path d="m45 69 9 10 19-21" stroke="var(--paper)" stroke-width="6" stroke-linecap="square" />
      <path d="M102 57h87m-87 14h69m-69 14h49" stroke="currentColor" stroke-width="4" />
    </g>
  </svg>
</template>
