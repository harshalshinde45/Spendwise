import { Router } from 'express';
import {
  register,
  login,
  getMe,
  refreshSession,
  logout,
  forgotPassword,
  resetPassword,
  verifyEmail,
  resendVerification,
  listSessions,
  revokeSession,
  logoutAllSessions,
  deleteAccount,
} from '../controllers/authController.js';
import { requireAuth } from '../middleware/auth.js';
import { requireDatabase } from '../config/database.js';

const router = Router();
router.use(requireDatabase);

router.post('/register', register);
router.post('/login', login);
router.post('/refresh', refreshSession);
router.post('/logout', logout);
router.post('/forgot-password', forgotPassword);
router.post('/reset-password', resetPassword);

router.get('/me', requireAuth, getMe);
router.post('/verify-email', requireAuth, verifyEmail);
router.post('/resend-verification', requireAuth, resendVerification);
router.get('/sessions', requireAuth, listSessions);
router.delete('/sessions/:familyId', requireAuth, revokeSession);
router.post('/logout-all', requireAuth, logoutAllSessions);
router.delete('/account', requireAuth, deleteAccount);

export default router;
