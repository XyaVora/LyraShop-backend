-- Link new checkout snapshots to their original cart rows. Do not link legacy orders,
-- whose carts were already cleared when the orders were created.
ALTER TABLE order_items ADD COLUMN checkout_cart_item_id BIGINT NULL;
