# Spring Chess

Szachy online dla dwóch graczy w przeglądarce. Całą logikę gry liczy serwer w Spring Boot: legalność ruchów,
szachy, koniec partii i ranking. Ruchy przechodzą między graczami na żywo przez WebSockety, a widoki są
renderowane w Thymeleaf.

![Partia w toku](docs/game.webp)

## Co działa

- Rejestracja, logowanie i profil gracza (Spring Security, hasła w bcrypt).
- Lobby: wybierasz tryb (Bullet, Blitz, Classical), a serwer dobiera przeciwnika przez WebSocket i zakłada partię.
- Partia na żywo: przeciąganie figur, walidacja ruchów po stronie serwera (nie da się ruszyć cudzą figurą
  ani zrobić nielegalnego ruchu), lista ruchów, propozycja remisu, poddanie.
- Wykrywanie szacha, mata i pata.
- Rankingi dla trybów gry: +20 punktów za wygraną, −20 za porażkę, +2 za remis. Pozycje przeliczają się po każdej
  partii (ta sama liczba punktów = ta sama pozycja), a ogólny ranking gracza widać w lobby.
- Historia rozegranych partii i podgląd zakończonej partii.
- Panel administratora: użytkownicy, partie, tryby gry.

W planach: filtrowanie i sortowanie tabeli rankingowej i historii partii.

## Technologie

- Java 21, Spring Boot 3.3 (MVC, Security, WebSocket, Data JPA)
- Thymeleaf, Bootstrap, JavaScript (moduły ES)
- MySQL 8
- JUnit 5 i Mockito

## Uruchomienie

Najprościej z Dockerem: baza MySQL w kontenerze, aplikacja z `Dockerfile` w repozytorium.

```bash
docker network create chess
docker run -d --name chess-db --network chess \
  -e MYSQL_DATABASE=chess_db -e MYSQL_USER=chess -e MYSQL_PASSWORD=chess -e MYSQL_RANDOM_ROOT_PASSWORD=yes \
  mysql:8.4
docker build -t spring-chess .
docker run -d --name chess-app --network chess -p 8080:8080 \
  -e JDBC_URL=jdbc:mysql://chess-db:3306/chess_db -e MYSQL_USER=chess -e MYSQL_PASSWORD=chess \
  spring-chess
```

Aplikacja działa pod http://localhost:8080. Tabele zakłada Hibernate przy pierwszym starcie. Potem można załadować
przykładowe dane (10 graczy, rankingi, rozegrane partie):

```bash
docker exec -i chess-db mysql -u chess -pchess chess_db < src/main/resources/database.sql
```

Wszystkie konta z danych przykładowych mają hasło `haslo`. Konta `jan_kowalski` i `anna_nowak` mają rolę
administratora. Żeby zagrać, zaloguj się na dwa konta w dwóch oknach (jedno w trybie incognito) i w obu wybierz
ten sam tryb w lobby.

Bez Dockera: ustaw zmienne środowiskowe `JDBC_URL`, `MYSQL_USER`, `MYSQL_PASSWORD` i uruchom `./mvnw spring-boot:run`.

Ustawienia (`application.properties` albo zmienne środowiskowe):

| Ustawienie | Opis |
|---|---|
| `JDBC_URL`, `MYSQL_USER`, `MYSQL_PASSWORD` | połączenie z bazą |
| `app.websocket.allowed-origins` | dodatkowe dozwolone originy WebSocketów (np. inna domena frontu); połączenia z tej samej domeny są dozwolone zawsze |
| `server.forward-headers-strategy=framework` | za reverse proxy (nginx, Caddy), żeby przekierowania i WebSockety używały publicznego adresu |

## Testy

```bash
./mvnw test -Dtest='EndGameServiceImplTest,RankingPositionServiceImplTest'
```

Testy jednostkowe rankingu i końca partii nie potrzebują bazy. Pełny `./mvnw test` uruchamia też test kontekstu
Springa, który wymaga działającej bazy MySQL.
