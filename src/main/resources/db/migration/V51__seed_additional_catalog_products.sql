-- =============================================================================
--  V51 — Seed 20 Additional Fashion Catalog Products (5 per Category)
-- =============================================================================

-- 1. PRODUCTS (20 items: IDs 0057..0076)
INSERT IGNORE INTO products (id, category_id, name, slug, description, base_price, is_active, version, created_at, updated_at) VALUES
-- Category 1: Thời trang nữ
(UUID_TO_BIN('20000000-0000-0000-0000-000000000057'), 1, 'Áo Len Poncho Dệt Kim Tua Rua Boho', 'ao-len-poncho-det-kim-tua-rua-boho', 'Chất len sợi cotton dệt mắt lưới thoáng nhẹ kết hợp viền tua rua phóng khoáng, lý tưởng cho những ngày thu dịu mát hoặc dạo phố cuối tuần.', 690000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000058'), 1, 'Áo Sơ Mi Cotton Thêu Hoa Nhí Tay Ngắn', 'ao-so-mi-cotton-theu-hoa-nhi-tay-ngan', 'Nền vải cotton poplin mềm mát với họa tiết hoa cúc thêu nổi tỉ mỉ ở thân trước, phom dáng trẻ trung dễ phối cùng quần jeans hoặc chân váy.', 540000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), 1, 'Đầm Midi Hoa Đỏ Cổ V Thắt Đai Eo', 'dam-midi-hoa-do-co-v-that-dai-eo', 'Thiết kế cổ V tôn dáng thanh thoát đi kèm đai eo bản vừa giúp cân đối tỷ lệ cơ thể, chất vải voan lụa có lót mềm mịn và rủ nhẹ.', 890000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000060'), 1, 'Đầm Maxi Chiffon Xanh Pastel Xẻ Tà Biển', 'dam-maxi-chiffon-xanh-pastel-xe-ta', 'Váy maxi dáng quấn bay bổng với chất chiffon mỏng nhẹ gam xanh pastel dịu mắt, hoàn hảo cho kỳ nghỉ dưỡng biển và tiệc ngoài trời.', 920000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000061'), 1, 'Quần Jogger Kaki Nữ Túi Hộp Cạp Chun', 'quan-jogger-kaki-nu-tui-hop-cap-chun', 'Vải kaki cotton mềm co giãn nhẹ, thiết kế túi hộp gọn gàng và bo gấu cổ chân tôn dáng năng động mà vẫn thanh lịch.', 580000.00, 1, 0, NOW(), NOW()),

-- Category 2: Thời trang nam
(UUID_TO_BIN('20000000-0000-0000-0000-000000000062'), 2, 'Áo Sơ Mi Nam Chambray Họa Tiết Chấm Nhỏ', 'ao-so-mi-nam-chambray-cham-nho', 'Chất vải chambray dệt sợi đôi bền nhẹ, họa tiết chấm dệt tinh tế mang lại vẻ ngoài lịch sự pha nét phóng khoáng cho công sở hiện đại.', 610000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000063'), 2, 'Áo Nỉ Sweatshirt Nam French Terry Cổ Tròn', 'ao-ni-sweatshirt-nam-french-terry', 'Vải nỉ chân cua French Terry 320gsm thoáng khí không xù lông, bo cổ và cổ tay chắc chắn theo tinh thần tối giản hàng ngày.', 560000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), 2, 'Áo Khoác Da Nam Moto Cổ Bẻ Khóa Kéo', 'ao-khoac-da-nam-moto-co-be-khoa-keo', 'Da thuộc bề mặt mịn dẻo dai, đường cắt vai đứng phom cùng hệ khóa kéo kim loại cao cấp tạo điểm nhấn mạnh mẽ và nam tính.', 2390000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000065'), 2, 'Bộ Tuxedo Nam Bespoke Ve Bóng Cổ Điển', 'bo-tuxedo-nam-bespoke-ve-bong-co-dien', 'Trang phục dạ tiệc may đo cao cấp với ve áo satin tinh xảo, chất liệu wool pha đứng phom chuẩn mực cho quý ông lịch lãm.', 3150000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000066'), 2, 'Quần Jean Nam Selvedge Denim Phom Đứng', 'quan-jean-nam-selvedge-denim-phom-dung', 'Vải denim biên đỏ dệt truyền thống dày dặn 13.5oz, phom ống đứng dễ mặc và giữ màu sắc nét qua thời gian sử dụng.', 790000.00, 1, 0, NOW(), NOW()),

-- Category 3: Giày dép
(UUID_TO_BIN('20000000-0000-0000-0000-000000000067'), 3, 'Giày Cao Gót Da Lộn Mũi Nhọn Navy 8cm', 'giay-cao-got-da-lon-mui-nhon-navy-8cm', 'Da lộn mềm mịn gam xanh navy sang trọng kết hợp gót cao 8cm thanh mảnh và lót đệm lòng bàn chân êm ái suốt ngày dài.', 860000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), 3, 'Giày Boot Nam Da Bò Cổ Lửng Dây Buộc', 'giay-boot-nam-da-bo-co-lung-day-buoc', 'Da bò sáp nguyên tấm khâu đế Goodyear bền chắc, cổ lửng ôm mắt cá chân và đế cao su có rãnh chống trượt bám đường tốt.', 1690000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000069'), 3, 'Giày Brogue Da Bò Đục Lỗ Patina Nâu Cognac', 'giay-brogue-da-bo-patina-nau-cognac', 'Họa tiết đục lỗ Wingtip cổ điển trên nền da bò Ý đánh màu patina nâu cognac thủ công, tôn phong thái lịch thiệp.', 1750000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000070'), 3, 'Giày Sneaker Da Lộn Phối Đế Gum Cổ Điển', 'giay-sneaker-da-lon-phoi-de-gum', 'Thân giày da lộn êm mềm kết hợp đế cao su lưu hóa êm nhẹ và đường khâu viền chắc chắn, phù hợp mọi phong cách dạo phố.', 890000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000071'), 3, 'Dép Sandal Nữ Hai Quai Khóa Kim Đế Trấu', 'dep-sandal-nu-hai-quai-de-trau', 'Đế trấu đúc công thái học nâng đỡ vòm chân tự nhiên, hai quai da lộn mềm có khóa chỉnh linh hoạt cho những bước đi nhẹ nhàng.', 460000.00, 1, 0, NOW(), NOW()),

-- Category 4: Phụ kiện
(UUID_TO_BIN('20000000-0000-0000-0000-000000000072'), 4, 'Túi Đeo Chéo Da Chần Bông Dây Xích Vàng', 'tui-deo-cheo-da-chan-bong-day-xich', 'Chất da bê mềm chần quả trám tinh xảo kết hợp dây đeo xích mạ vàng cổ điển, kích thước gọn nhẹ đủ đựng điện thoại và phụ kiện cần thiết.', 1590000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000073'), 4, 'Kính Mát Gọng Acetate Mắt Vuông Cổ Điển', 'kinh-mat-gong-acetate-mat-vuong-co-dien', 'Gọng acetate thủ công nhẹ bền kết hợp tròng kính chống tia UV400 giảm chói hiệu quả, phù hợp nhiều khuôn mặt.', 640000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000074'), 4, 'Dây Chuyền Ngọc Trai Nuôi Khóa Bạc Cao Cấp', 'day-chuyen-ngoc-trai-nuoi-khoa-bac', 'Chuỗi ngọc trai nước ngọt ánh xà cừ tự nhiên kết hợp khóa cài bạc 925 tinh tế, đóng hộp nhung sang trọng phù hợp làm quà tặng.', 1280000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000075'), 4, 'Đồng Hồ Unisex Mặt Tối Giản Dây Da Bê', 'dong-ho-unisex-mat-toi-gian-day-da-be', 'Thiết kế mặt tròn tối giản siêu mỏng 6mm, kính khoáng cứng chống trầy cùng dây da bê thật êm cổ tay.', 1490000.00, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000076'), 4, 'Mũ Lưỡi Trai Cotton Dệt Chéo Tối Giản', 'mu-luoi-trai-cotton-toi-gian', 'Vải cotton twill dày dặn đứng phom, dây cài sau điều chỉnh linh hoạt mang lại nét tối giản thanh lịch khi hoạt động ngoài trời.', 310000.00, 1, 0, NOW(), NOW());

-- 2. PRODUCT VARIANTS (56 variants)
INSERT IGNORE INTO product_variants (id, product_id, sku, size, color, price, stock, is_active, version, created_at, updated_at) VALUES
-- SP 57
(UUID_TO_BIN('30000000-0000-0000-0000-000000005701'), UUID_TO_BIN('20000000-0000-0000-0000-000000000057'), 'LEN-PONCHO-S-KEM', 'S', 'Trắng Kem', 690000.00, 24, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005702'), UUID_TO_BIN('20000000-0000-0000-0000-000000000057'), 'LEN-PONCHO-M-KEM', 'M', 'Trắng Kem', 690000.00, 30, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005703'), UUID_TO_BIN('20000000-0000-0000-0000-000000000057'), 'LEN-PONCHO-L-BE', 'L', 'Be Yến Mạch', 690000.00, 18, 1, 0, NOW(), NOW()),

-- SP 58
(UUID_TO_BIN('30000000-0000-0000-0000-000000005801'), UUID_TO_BIN('20000000-0000-0000-0000-000000000058'), 'SM-HOANHI-S-TRANG', 'S', 'Trắng', 540000.00, 32, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005802'), UUID_TO_BIN('20000000-0000-0000-0000-000000000058'), 'SM-HOANHI-M-TRANG', 'M', 'Trắng', 540000.00, 36, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005803'), UUID_TO_BIN('20000000-0000-0000-0000-000000000058'), 'SM-HOANHI-L-KEM', 'L', 'Trắng Kem', 540000.00, 20, 1, 0, NOW(), NOW()),

-- SP 59
(UUID_TO_BIN('30000000-0000-0000-0000-000000005901'), UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), 'DM-HOADO-S-DO', 'S', 'Đỏ Rượu Vang', 890000.00, 22, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005902'), UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), 'DM-HOADO-M-DO', 'M', 'Đỏ Rượu Vang', 890000.00, 28, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000005903'), UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), 'DM-HOADO-L-BURG', 'L', 'Đỏ Burgundy', 890000.00, 16, 1, 0, NOW(), NOW()),

-- SP 60
(UUID_TO_BIN('30000000-0000-0000-0000-000000006001'), UUID_TO_BIN('20000000-0000-0000-0000-000000000060'), 'MAXI-CHIFFON-S-XANH', 'S', 'Xanh Pastel', 920000.00, 25, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006002'), UUID_TO_BIN('20000000-0000-0000-0000-000000000060'), 'MAXI-CHIFFON-M-XANH', 'M', 'Xanh Pastel', 920000.00, 30, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006003'), UUID_TO_BIN('20000000-0000-0000-0000-000000000060'), 'MAXI-CHIFFON-L-BABY', 'L', 'Xanh Baby', 920000.00, 20, 1, 0, NOW(), NOW()),

-- SP 61
(UUID_TO_BIN('30000000-0000-0000-0000-000000006101'), UUID_TO_BIN('20000000-0000-0000-0000-000000000061'), 'JG-KAKI-S-HONG', 'S', 'Hồng Nude', 580000.00, 26, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006102'), UUID_TO_BIN('20000000-0000-0000-0000-000000000061'), 'JG-KAKI-M-HONG', 'M', 'Hồng Nude', 580000.00, 34, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006103'), UUID_TO_BIN('20000000-0000-0000-0000-000000000061'), 'JG-KAKI-L-BE', 'L', 'Be Khaki', 580000.00, 24, 1, 0, NOW(), NOW()),

-- SP 62
(UUID_TO_BIN('30000000-0000-0000-0000-000000006201'), UUID_TO_BIN('20000000-0000-0000-0000-000000000062'), 'SM-CHAMBRAY-M-DENIM', 'M', 'Xanh Denim', 610000.00, 30, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006202'), UUID_TO_BIN('20000000-0000-0000-0000-000000000062'), 'SM-CHAMBRAY-L-DENIM', 'L', 'Xanh Denim', 610000.00, 35, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006203'), UUID_TO_BIN('20000000-0000-0000-0000-000000000062'), 'SM-CHAMBRAY-XL-NAVY', 'XL', 'Xanh Navy', 610000.00, 22, 1, 0, NOW(), NOW()),

-- SP 63
(UUID_TO_BIN('30000000-0000-0000-0000-000000006301'), UUID_TO_BIN('20000000-0000-0000-0000-000000000063'), 'SW-TERRY-M-TRANG', 'M', 'Trắng', 560000.00, 40, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006302'), UUID_TO_BIN('20000000-0000-0000-0000-000000000063'), 'SW-TERRY-L-TRANG', 'L', 'Trắng', 560000.00, 35, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006303'), UUID_TO_BIN('20000000-0000-0000-0000-000000000063'), 'SW-TERRY-XL-XAM', 'XL', 'Xám Tiêu', 560000.00, 25, 1, 0, NOW(), NOW()),

-- SP 64
(UUID_TO_BIN('30000000-0000-0000-0000-000000006401'), UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), 'AK-MOTO-M-DEN', 'M', 'Đen', 2390000.00, 14, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006402'), UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), 'AK-MOTO-L-DEN', 'L', 'Đen', 2390000.00, 18, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006403'), UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), 'AK-MOTO-XL-NAU', 'XL', 'Nâu Socola', 2390000.00, 12, 1, 0, NOW(), NOW()),

-- SP 65
(UUID_TO_BIN('30000000-0000-0000-0000-000000006501'), UUID_TO_BIN('20000000-0000-0000-0000-000000000065'), 'TUX-BESPOKE-48-DEN', '48 (M)', 'Đen', 3150000.00, 10, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006502'), UUID_TO_BIN('20000000-0000-0000-0000-000000000065'), 'TUX-BESPOKE-50-DEN', '50 (L)', 'Đen', 3150000.00, 14, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006503'), UUID_TO_BIN('20000000-0000-0000-0000-000000000065'), 'TUX-BESPOKE-52-NAVY', '52 (XL)', 'Xanh Navy', 3150000.00, 10, 1, 0, NOW(), NOW()),

-- SP 66
(UUID_TO_BIN('30000000-0000-0000-0000-000000006601'), UUID_TO_BIN('20000000-0000-0000-0000-000000000066'), 'JN-SELVEDGE-30-CHAM', '30', 'Xanh Chàm', 790000.00, 28, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006602'), UUID_TO_BIN('20000000-0000-0000-0000-000000000066'), 'JN-SELVEDGE-32-CHAM', '32', 'Xanh Chàm', 790000.00, 35, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006603'), UUID_TO_BIN('20000000-0000-0000-0000-000000000066'), 'JN-SELVEDGE-34-DEN', '34', 'Đen', 790000.00, 25, 1, 0, NOW(), NOW()),

-- SP 67
(UUID_TO_BIN('30000000-0000-0000-0000-000000006701'), UUID_TO_BIN('20000000-0000-0000-0000-000000000067'), 'CG-SUEDE-36-NAVY', '36', 'Xanh Navy', 860000.00, 20, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006702'), UUID_TO_BIN('20000000-0000-0000-0000-000000000067'), 'CG-SUEDE-37-NAVY', '37', 'Xanh Navy', 860000.00, 25, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006703'), UUID_TO_BIN('20000000-0000-0000-0000-000000000067'), 'CG-SUEDE-38-DEN', '38', 'Đen', 860000.00, 18, 1, 0, NOW(), NOW()),

-- SP 68
(UUID_TO_BIN('30000000-0000-0000-0000-000000006801'), UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), 'BT-LACEUP-40-NAU', '40', 'Nâu Đậm', 1690000.00, 18, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006802'), UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), 'BT-LACEUP-41-NAU', '41', 'Nâu Đậm', 1690000.00, 22, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006803'), UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), 'BT-LACEUP-42-DEN', '42', 'Đen', 1690000.00, 16, 1, 0, NOW(), NOW()),

-- SP 69
(UUID_TO_BIN('30000000-0000-0000-0000-000000006901'), UUID_TO_BIN('20000000-0000-0000-0000-000000000069'), 'BR-COGNAC-40-NAU', '40', 'Nâu Cổ Điển', 1750000.00, 16, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006902'), UUID_TO_BIN('20000000-0000-0000-0000-000000000069'), 'BR-COGNAC-41-NAU', '41', 'Nâu Cổ Điển', 1750000.00, 20, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000006903'), UUID_TO_BIN('20000000-0000-0000-0000-000000000069'), 'BR-COGNAC-42-HATDE', '42', 'Nâu Hạt Dẻ', 1750000.00, 15, 1, 0, NOW(), NOW()),

-- SP 70
(UUID_TO_BIN('30000000-0000-0000-0000-000000007001'), UUID_TO_BIN('20000000-0000-0000-0000-000000000070'), 'SNK-GUM-40-BO', '40', 'Vàng Bò', 890000.00, 28, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007002'), UUID_TO_BIN('20000000-0000-0000-0000-000000000070'), 'SNK-GUM-41-BO', '41', 'Vàng Bò', 890000.00, 32, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007003'), UUID_TO_BIN('20000000-0000-0000-0000-000000000070'), 'SNK-GUM-42-CAMEL', '42', 'Nâu Camel', 890000.00, 24, 1, 0, NOW(), NOW()),

-- SP 71
(UUID_TO_BIN('30000000-0000-0000-0000-000000007101'), UUID_TO_BIN('20000000-0000-0000-0000-000000000071'), 'SD-TRAUNU-36-BE', '36', 'Be Kem', 460000.00, 30, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007102'), UUID_TO_BIN('20000000-0000-0000-0000-000000000071'), 'SD-TRAUNU-37-BE', '37', 'Be Kem', 460000.00, 35, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007103'), UUID_TO_BIN('20000000-0000-0000-0000-000000000071'), 'SD-TRAUNU-38-NAU', '38', 'Nâu Tây', 460000.00, 24, 1, 0, NOW(), NOW()),

-- SP 72
(UUID_TO_BIN('30000000-0000-0000-0000-000000007201'), UUID_TO_BIN('20000000-0000-0000-0000-000000000072'), 'BAG-QUILT-FREE-DEN', 'Freesize', 'Đen', 1590000.00, 20, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007202'), UUID_TO_BIN('20000000-0000-0000-0000-000000000072'), 'BAG-QUILT-FREE-BE', 'Freesize', 'Be', 1590000.00, 15, 1, 0, NOW(), NOW()),

-- SP 73
(UUID_TO_BIN('30000000-0000-0000-0000-000000007301'), UUID_TO_BIN('20000000-0000-0000-0000-000000000073'), 'KM-WAY-FREE-DEN', 'Freesize', 'Đen Bóng', 640000.00, 36, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007302'), UUID_TO_BIN('20000000-0000-0000-0000-000000000073'), 'KM-WAY-FREE-NAU', 'Freesize', 'Đồi Mồi Nâu', 640000.00, 28, 1, 0, NOW(), NOW()),

-- SP 74
(UUID_TO_BIN('30000000-0000-0000-0000-000000007401'), UUID_TO_BIN('20000000-0000-0000-0000-000000000074'), 'DC-PEARL-42-TRANG', 'Freesize', 'Trắng Tinh', 1280000.00, 22, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007402'), UUID_TO_BIN('20000000-0000-0000-0000-000000000074'), 'DC-PEARL-42-BAC', 'Freesize', 'Ánh Bạc', 1280000.00, 18, 1, 0, NOW(), NOW()),

-- SP 75
(UUID_TO_BIN('30000000-0000-0000-0000-000000007501'), UUID_TO_BIN('20000000-0000-0000-0000-000000000075'), 'DH-MIN-40-NAU', 'Mặt 40mm', 'Dây Nâu Mặt Trắng', 1490000.00, 20, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007502'), UUID_TO_BIN('20000000-0000-0000-0000-000000000075'), 'DH-MIN-40-DEN', 'Mặt 40mm', 'Dây Đen Mặt Đen', 1490000.00, 16, 1, 0, NOW(), NOW()),

-- SP 76
(UUID_TO_BIN('30000000-0000-0000-0000-000000007601'), UUID_TO_BIN('20000000-0000-0000-0000-000000000076'), 'MU-CAP-FREE-TRANG', 'Freesize', 'Trắng', 310000.00, 45, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007602'), UUID_TO_BIN('20000000-0000-0000-0000-000000000076'), 'MU-CAP-FREE-DEN', 'Freesize', 'Đen', 310000.00, 40, 1, 0, NOW(), NOW()),
(UUID_TO_BIN('30000000-0000-0000-0000-000000007603'), UUID_TO_BIN('20000000-0000-0000-0000-000000000076'), 'MU-CAP-FREE-NAVY', 'Freesize', 'Xanh Navy', 310000.00, 35, 1, 0, NOW(), NOW());

-- 3. PRODUCT IMAGES (20 verified images, safe against duplicate runs)
INSERT INTO product_images (product_id, variant_id, url, sort_order, is_primary, created_at)
SELECT seed.product_id, NULL, seed.url, 0, 1, NOW()
FROM (
    SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000057') AS product_id, 'https://images.unsplash.com/photo-1434389677669-e08b4cac3105?w=800' AS url
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000058'), 'https://images.unsplash.com/photo-1564257631407-4deb1f99d992?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), 'https://images.unsplash.com/photo-1572804013309-59a88b7e92f1?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000060'), 'https://images.unsplash.com/photo-1539008835657-9e8e9680c956?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000061'), 'https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000062'), 'https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000063'), 'https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), 'https://images.unsplash.com/photo-1551028719-00167b16eac5?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000065'), 'https://images.unsplash.com/photo-1507679799987-c73779587ccf?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000066'), 'https://images.unsplash.com/photo-1542272604-787c3835535d?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000067'), 'https://images.unsplash.com/photo-1515347619252-60a4bf4fff4f?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), 'https://images.unsplash.com/photo-1608256246200-53e635b5b65f?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000069'), 'https://images.unsplash.com/photo-1449505278894-297fdb3edbc1?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000070'), 'https://images.unsplash.com/photo-1549298916-b41d501d3772?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000071'), 'https://images.unsplash.com/photo-1603487742131-4160ec999306?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000072'), 'https://images.unsplash.com/photo-1548036328-c9fa89d128fa?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000073'), 'https://images.unsplash.com/photo-1572635196237-14b3f281503f?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000074'), 'https://images.unsplash.com/photo-1515562141207-7a88fb7ce338?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000075'), 'https://images.unsplash.com/photo-1524592094714-0f0654e20314?w=800'
    UNION ALL SELECT UUID_TO_BIN('20000000-0000-0000-0000-000000000076'), 'https://images.unsplash.com/photo-1588850561407-ed78c282e89b?w=800'
) AS seed
WHERE EXISTS (SELECT 1 FROM products p WHERE p.id = seed.product_id)
  AND NOT EXISTS (SELECT 1 FROM product_images existing WHERE existing.product_id = seed.product_id AND existing.url = seed.url);

-- 4. REVIEWS (8 sample reviews across new products)
INSERT IGNORE INTO reviews (product_id, user_id, rating, comment, created_at) VALUES
(UUID_TO_BIN('20000000-0000-0000-0000-000000000057'), UUID_TO_BIN('10000000-0000-0000-0000-000000000003'), 5, 'Chất len dệt kim thoáng nhẹ, tua rua may rất đều và lên ảnh cực kỳ thơ.', NOW() - INTERVAL 3 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), UUID_TO_BIN('10000000-0000-0000-0000-000000000002'), 5, 'Màu đỏ hoa rất tôn da, đai eo thắt gọn gàng mặc đi tiệc cưới ai cũng khen.', NOW() - INTERVAL 2 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000059'), UUID_TO_BIN('10000000-0000-0000-0000-000000000003'), 5, 'Vải voan lót mịn mát, đường may kỹ không một sợi chỉ thừa.', NOW() - INTERVAL 1 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), UUID_TO_BIN('10000000-0000-0000-0000-000000000004'), 5, 'Phom áo khoác da moto đứng vai cực ngầu, khóa kéo mượt và chắc chắn.', NOW() - INTERVAL 2 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000064'), UUID_TO_BIN('10000000-0000-0000-0000-000000000002'), 5, 'Chất da mềm mịn, mặc đi dạo tối vừa ấm vừa sang.', NOW() - INTERVAL 1 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000068'), UUID_TO_BIN('10000000-0000-0000-0000-000000000004'), 5, 'Boot da bò dày dặn nhưng không bị cứng cổ chân, đế bám rất chắc.', NOW() - INTERVAL 3 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000072'), UUID_TO_BIN('10000000-0000-0000-0000-000000000003'), 5, 'Túi da chần bông sang trọng, dây xích sáng bóng đựng vừa điện thoại và ví nhỏ.', NOW() - INTERVAL 2 DAY),
(UUID_TO_BIN('20000000-0000-0000-0000-000000000074'), UUID_TO_BIN('10000000-0000-0000-0000-000000000003'), 5, 'Ngọc trai ánh sáng đều đẹp, hộp đựng chỉn chu rất thích hợp làm quà tặng.', NOW() - INTERVAL 1 DAY);

-- 5. PROMOTION PRODUCTS (4 selected products, 1 per category, on Mùa Sale if present)
INSERT IGNORE INTO promotion_products (promotion_id, product_id, sale_price, original_price, discount_percent)
SELECT promo.id, prod.id, ROUND(prod.base_price * 0.8, 2), prod.base_price, 20
FROM promotions promo
JOIN products prod ON prod.id IN (
    UUID_TO_BIN('20000000-0000-0000-0000-000000000059'),
    UUID_TO_BIN('20000000-0000-0000-0000-000000000064'),
    UUID_TO_BIN('20000000-0000-0000-0000-000000000068'),
    UUID_TO_BIN('20000000-0000-0000-0000-000000000072')
)
WHERE promo.id = UUID_TO_BIN('60000000-0000-0000-0000-000000000001');
