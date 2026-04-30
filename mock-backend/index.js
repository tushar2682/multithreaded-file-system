const express = require('express');
const cors = require('cors');
const app = express();
const port = 8085;

app.use(cors());
app.use(express.json());

// Log all requests
app.use((req, res, next) => {
  console.log(`[${new Date().toISOString()}] ${req.method} ${req.url}`);
  next();
});

app.get('/api/v1/transfer/ping', (req, res) => {
  res.send('File Transfer Service (Mock) is ONLINE');
});

// Auth Endpoints
app.post('/api/v1/auth/register', (req, res) => {
  res.json({
    success: true,
    message: 'User registered successfully (Mock)',
    data: { userId: 'user-' + Date.now() }
  });
});

app.post('/api/v1/auth/login', (req, res) => {
  res.json({
    success: true,
    message: 'Logged in successfully (Mock)',
    data: { token: 'mock-jwt-token-' + Date.now() }
  });
});

app.post('/api/v1/auth/token', (req, res) => {
  res.json({
    success: true,
    message: 'Token issued (Mock)',
    data: { 
      token: 'mock-server-token-' + Date.now(),
      serviceId: req.body.clientId 
    }
  });
});

app.post('/api/v1/transfer/initiate', (req, res) => {
  res.json({
    success: true,
    message: 'Transfer initiated successfully (Mock)',
    data: {
      jobId: 'mock-job-' + Date.now(),
      status: 'IN_PROGRESS',
      progressPercent: 0,
      chunksReceived: 0,
      totalChunks: 10
    }
  });
});

app.get('/api/v1/transfer/:jobId', (req, res) => {
  res.json({
    success: true,
    data: {
      jobId: req.params.jobId,
      status: 'IN_PROGRESS',
      progressPercent: Math.floor(Math.random() * 100),
      chunksReceived: 5,
      totalChunks: 10,
      aiClassifiedTag: 'DOCUMENT',
      anomalyDetected: false
    }
  });
});

app.post('/api/v1/transfer/:jobId/cancel', (req, res) => {
  res.json({
    success: true,
    message: 'Transfer cancelled (Mock)',
    data: null
  });
});

app.listen(port, () => {
  console.log(`✅ Mock server running at http://localhost:${port}`);
});
