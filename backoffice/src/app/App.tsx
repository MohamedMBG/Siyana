import { fr } from './fr';

export function App() {
  return (
    <>
      <header>{fr.productName}</header>
      <main>
        <h1>{fr.heading}</h1>
        <p>{fr.availability}</p>
      </main>
    </>
  );
}
