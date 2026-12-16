import cloudflare from '@cloudflare/oxlint-config'
import { defineConfig } from 'oxlint'

export default defineConfig({
  extends: [cloudflare],
  env: cloudflare.env,
  ignorePatterns: [...cloudflare.ignorePatterns, 'dist/**'],
  rules: {
    'typescript/no-floating-promises': 'off',
    'typescript/use-unknown-in-catch-callback-variable': 'off',
    'curly': 'off',
    'eqeqeq': 'off',
    'import/no-namespace': 'off',
    'no-unused-vars': 'off',
    'quality/no-conditional-empty-object-spread': 'off',
    'react-hooks/exhaustive-deps': 'off',
    'react/button-has-type': 'off',
    'react/purity': 'off',
    'react/set-state-in-effect': 'off',
    'unicorn/catch-error-name': 'off',
    'unicorn/numeric-separators-style': 'off',
    'unicorn/prefer-at': 'off',
    'unicorn/prefer-node-protocol': 'off',
    'unicorn/prefer-string-replace-all': 'off',
  },
})
