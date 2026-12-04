'use strict';
const path = require('node:path');
const { createApp } = require('./app');

const PORT = Number(process.env.PORT) || 3000;
const dataDir = process.env.DATA_DIR || path.join(__dirname, '..', 'data');

const app = createApp({ dataDir });
app.listen(PORT, '0.0.0.0', () => {
  console.log(`Ugly Pets API listening on http://localhost:${PORT} (data: ${dataDir})`);
});
