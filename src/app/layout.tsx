import type { Metadata } from 'next';
import { Heebo } from 'next/font/google';
import './globals.css';

const heebo = Heebo({
  subsets: ['hebrew', 'latin'],
  weight: ['400', '500', '600', '700', '800'],
  variable: '--font-heebo',
  display: 'swap',
});

export const metadata: Metadata = {
  title: 'איתור מלאי תרופות | סופר-פארם ומכבי פארם',
  description:
    'חיפוש זמינות תרופות בזמן אמת בסניפי סופר-פארם ומכבי פארם בקרבתך, כולל ארון תרופות שמור ופיצול הזמנה חכם בין סניפים.',
};

export default function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {
  return (
    <html lang="he" dir="rtl" className={heebo.variable}>
      <body className="min-h-screen bg-[#FAFAF8] text-[#18221D]">{children}</body>
    </html>
  );
}
