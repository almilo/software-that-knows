import { useMemo } from "react";
import { createBrowserRouter, Navigate, NavLink, Outlet, type RouteObject, RouterProvider } from "react-router";
import type { Session } from "../api";
import { ListPage } from "./ListPage";
import { useSession, useSignOut } from "./server";
import { SignIn } from "./SignIn";

type Account = NonNullable<Session["account"]>;

export function App() {
  const { data: session, error } = useSession();
  if (error) return <p role="alert">{error.message}</p>;
  return session ? <Pages session={session} /> : null;
}

function Pages({ session: { title, account } }: { session: Session }) {
  const router = useMemo(() => createBrowserRouter(routes(title, account)), [title, account]);
  return <RouterProvider router={router} />;
}

// Without an account, every address leads to the sign-in; with one, the sign-in leads to the first page.
function routes(title: string, account: Account | null): RouteObject[] {
  if (!account)
    return [
      { path: "/login", element: <SignIn title={title} /> },
      { path: "*", element: <Navigate to="/login" replace /> },
    ];
  const [first] = account.pages;
  return [
    {
      element: <Layout title={title} account={account} />,
      children: [
        ...account.pages.map((page) => ({
          path: `/${page.route}`,
          element: <ListPage key={page.name} page={page} title={title} />,
        })),
        { path: "*", element: first ? <Navigate to={`/${first.route}`} replace /> : null },
      ],
    },
  ];
}

function Layout({ title, account }: { title: string; account: Account }) {
  const { mutate: signOut } = useSignOut();
  return (
    <>
      <header>
        <strong>{title}</strong>
        <nav>
          {account.pages.map(({ route, label }) => (
            <NavLink key={route} to={`/${route}`}>
              {label}
            </NavLink>
          ))}
        </nav>
        <span>
          {account.name}, {account.role.toLowerCase()}
        </span>
        <button type="button" onClick={() => signOut()}>
          Log out
        </button>
      </header>
      <main>
        <Outlet />
      </main>
    </>
  );
}
