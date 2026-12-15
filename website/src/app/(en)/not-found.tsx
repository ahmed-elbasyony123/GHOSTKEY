import Link from "next/link";

export default function NotFound() {
  return (
    <section className="max-w-3xl mx-auto px-4 sm:px-6 py-24 text-center space-y-5">
      <p className="text-xs font-mono uppercase tracking-widest text-accent">404</p>
      <h1 className="text-3xl sm:text-4xl font-extrabold text-text">Page Not Found</h1>
      <p className="text-sm text-muted">
        The requested page on Owly Software (GhostKey) could not be found.
      </p>
      <div className="flex items-center justify-center gap-3 pt-2">
        <Link
          href="/"
          className="px-5 py-2.5 rounded-xl font-bold text-sm bg-accent text-white"
        >
          English Home
        </Link>
        <Link
          href="/ar/"
          className="px-5 py-2.5 rounded-xl font-bold text-sm bg-surface border border-border text-text"
        >
          الصفحة الرئيسية (عربي)
        </Link>
      </div>
    </section>
  );
}
