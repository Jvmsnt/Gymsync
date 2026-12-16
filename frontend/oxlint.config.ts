import cloudflare from '@cloudflare/oxlint-config'
import { defineConfig } from 'oxlint'

export default defineConfig({
  extends: [cloudflare],
  env: cloudflare.env,
  ignorePatterns: [...cloudflare.ignorePatterns, 'dist/**'],
  rules: {
    'react-hooks/exhaustive-deps': 'off',
    'react/purity': 'off',
    'react/set-state-in-effect': 'off',
  },
})
