import { defineConfig } from 'vitest/config';

// Run date tests in India's time zone, where UTC dates are a day behind
// between midnight and 05:30. Workers inherit this.
process.env.TZ = 'Asia/Kolkata';

export default defineConfig({
  test: {
    include: ['tests/unit/**/*.test.ts'],
    environment: 'node',
  },
});
