import type { SubmitEvent } from "react";
import { useSignIn } from "./server";

export function SignIn({ title }: { title: string }) {
  const { mutate: signIn, error, isPending } = useSignIn();
  return (
    <main className="sign-in">
      <title>{title}</title>
      <h1>{title}</h1>
      <form onSubmit={submit}>
        <label>
          Username
          <input name="name" autoComplete="username" required />
        </label>
        <label>
          Password
          <input name="password" type="password" autoComplete="current-password" required />
        </label>
        {error && <p role="alert">The username or the password is not correct.</p>}
        <button type="submit" disabled={isPending}>
          Log in
        </button>
      </form>
    </main>
  );

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    signIn({ name: String(fields.get("name")), password: String(fields.get("password")) });
  }
}
