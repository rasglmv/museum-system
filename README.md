# Музей: экскурсии

Музей бронирует экскурсии для посетителей.

Автор: Галимов Расул Аскерович, группа ЗПЗ.24

## Состав системы
- gateway — nginx, единственный вход :8080
- visitors-service — посетители, CRUD
- excursion-bookings-service — брони экскурсий, CRUD, кэш Redis, вызывает другие сервисы
- notify-service — уведомления в лог
- PostgreSQL 16 (volume db_data), Redis 7

## Запуск
```bash
cp .env.example .env    # и заполнить значения
docker compose up -d --build
docker compose ps

## Документация
Схемы C4 — docs/architecture.md, картинки — docs/*.png, конфликт — git-conflict.md.
Образы: rasglmv/museum-visitors:1.0, rasglmv/museum-excursion-bookings:1.0, rasglmv/museum-notify:1.0.


## Портфолио
- Паспорт проекта: portfolio/Pasport_proekta_Galimov.pdf
- Презентация: portfolio/Prezentatsiya_Galimov.pdf
- Отчёт со скриншотами: portfolio/Otchet_Galimov.pdf


