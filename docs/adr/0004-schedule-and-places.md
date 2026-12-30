# Schedule and places

- The order of the stops decides their times. A time fixed by hand wins, and the following stops start
  from it.
- Days end at 23:00 and what does not fit moves to the next day, with no limit of days. The hour is not
  editable.
- The same place can be in a plan twice (leave and come back), after confirming it.
- A place used in a plan cannot be deleted: it would destroy other people's itineraries.
- Creating places straight from the import map never touches one that already exists: an admin may have
  edited it.
- OpenStreetMap is queried only when an admin asks for it. Moving the map reads what is already saved.
- The user calendar is read-only and shows only plans you own or joined, never pending invitations.
- A plan has one city, but its stops can be in another: a day trip does not change the plan's city, and
  its prices stay in that city's currency. Nothing is converted.
- Whether a plan has passed depends on the day in its city, not on where the person looking at it is.
- The city a visitor sees is guessed from the browser's time zone, never from the IP address, and is New
  York when no city matches. What they choose lives in a cookie, not in the account. A shared link opens in
  its own city without changing that choice.
